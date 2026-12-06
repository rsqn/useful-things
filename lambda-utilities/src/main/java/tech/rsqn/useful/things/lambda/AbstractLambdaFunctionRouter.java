package tech.rsqn.useful.things.lambda;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.http.HttpStatus;
import tech.rsqn.useful.things.lambda.exceptions.ErrorCode;
import tech.rsqn.useful.things.lambda.model.ApiGatewayResponse;
import tech.rsqn.useful.things.lambda.model.HttpRequestDto;
import tech.rsqn.useful.things.lambda.model.HttpResponseDto;

import java.util.Date;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * API Gateway HTTP API (v2) → Spring {@link AbstractHttpFunction} router.
 *
 * <p>When no {@link ApplicationContext} is injected, the router lazily boots one from
 * {@link #getSpringConfigurationClasses()}. The default uses <strong>every</strong> mapped
 * handler class (not only the first requested path). Spring Boot services should override
 * that method to return their {@code @SpringBootApplication} class so component-scan and
 * shared beans (JWT, Dynamo, …) are available — otherwise the first warm path (often
 * {@code /health}) used to freeze a one-handler context and later routes failed with
 * {@link NoSuchBeanDefinitionException}.
 */
public abstract class AbstractLambdaFunctionRouter implements RequestHandler<APIGatewayV2HTTPEvent, ApiGatewayResponse> {
    private static final Logger LOG = LoggerFactory.getLogger(AbstractLambdaFunctionRouter.class);

    private final Object contextLock = new Object();

    @Autowired(required = false)
    private ApplicationContext applicationContext;

    protected abstract Map<String, Class> getMappings();

    /**
     * Configuration / annotated classes used when lazily creating an
     * {@link AnnotationConfigApplicationContext}.
     *
     * <p>Default: distinct values from {@link #getMappings()} so every registered handler
     * is a bean after the first request. Prefer overriding with the service
     * {@code Application} (or other root {@code @Configuration}) when handlers depend on
     * shared components via component-scan.
     */
    protected Class<?>[] getSpringConfigurationClasses() {
        Map<String, Class> mappings = getMappings();
        if (mappings == null || mappings.isEmpty()) {
            return new Class<?>[0];
        }
        Set<Class<?>> unique = new LinkedHashSet<>();
        for (Class<?> handlerClass : mappings.values()) {
            if (handlerClass != null) {
                unique.add(handlerClass);
            }
        }
        return unique.toArray(new Class<?>[0]);
    }

    private AbstractHttpFunction resolve(APIGatewayV2HTTPEvent req) {
        String key = req.getRawPath();
        LOG.debug("Resolving handler for " + key);
        Class functionClass = getMappings().get(key);

        if (functionClass != null) {
            LOG.debug("Resolved function for " + key + " to " + functionClass.getSimpleName());
            return resolveBean(functionClass);
        } else {
            LOG.warn("Unable to resolve function for " + key);
            throw new RuntimeException("Unable to find function for " + key);
        }
    }

    private AbstractHttpFunction resolveBean(Class c) {
        ensureApplicationContext();
        try {
            AbstractHttpFunction function = (AbstractHttpFunction) applicationContext.getBean(c);
            if (function == null) {
                LOG.warn("Unable to find bean for class " + c.getSimpleName());
                throw new RuntimeException("Unable to find bean for class " + c.getSimpleName());
            }
            return function;
        } catch (NoSuchBeanDefinitionException ex) {
            LOG.warn("No Spring bean for handler {} — context roots may be incomplete (override getSpringConfigurationClasses)",
                    c.getSimpleName());
            throw ex;
        }
    }

    private void ensureApplicationContext() {
        if (applicationContext != null) {
            return;
        }
        synchronized (contextLock) {
            if (applicationContext != null) {
                return;
            }
            Class<?>[] roots = getSpringConfigurationClasses();
            if (roots == null || roots.length == 0) {
                throw new IllegalStateException(
                        "No Spring configuration classes: override getSpringConfigurationClasses() "
                                + "or register at least one handler in getMappings()");
            }
            LOG.info("Lazily creating AnnotationConfigApplicationContext from {} root class(es)", roots.length);
            applicationContext = new AnnotationConfigApplicationContext(roots);
        }
    }

    /** Visible for tests — current context after lazy boot / injection. */
    ApplicationContext getApplicationContextForTests() {
        return applicationContext;
    }

    private ApiGatewayResponse callFunction(APIGatewayV2HTTPEvent event, Context context) {
        HttpResponseDto responseDto = null;
        AbstractHttpFunction function = resolve(event);
        try {
            Object v = function.handle(new HttpRequestDto().with(event), context);
            if (v instanceof HttpResponseDto) {
                responseDto = (HttpResponseDto) v;
                LOG.info("got a response DTO " + responseDto);
            } else {
                responseDto = new HttpResponseDto().ok(v);
                LOG.info("got a value - so making DTO " + responseDto);
            }
        } catch (ErrorCode ec) {
            responseDto = new HttpResponseDto().status(ec.getCode(), ec.getMessage());
            LOG.warn("Got an errorCode so making DTO " + responseDto);
        } catch (Exception ex) {
            LOG.warn(ex.getMessage(), ex);
            responseDto = new HttpResponseDto().status(500).error(ex.getMessage());
            LOG.warn("Got an Exception so making DTO " + responseDto);

        }
        return responseDto.toResponse();
    }

    public ApiGatewayResponse handleRequest(APIGatewayV2HTTPEvent httpEvent, Context context) {
        try {
            LOG.debug("ProxyRequest " + httpEvent.toString());
            if (httpEvent.getHeaders() == null && httpEvent.getRequestContext().getHttp().getMethod() == null) {
                LOG.debug("v2 This seems to be a keepalive. returning");
                return null;
            }
            if ("GET".equals(httpEvent.getRequestContext().getHttp().getMethod())) {
                if (httpEvent.getQueryStringParameters() != null) {
                    if ("true".equals(httpEvent.getQueryStringParameters().get("ping"))) {
                        LOG.debug("v2 This seems to be a ping. returning an OK");
                        return ApiGatewayResponse.builder()
                                .withNoCache()
                                .setStatusCode(HttpStatus.OK.value())
                                .setRawBody(new Date().toString())
                                .build();
                    }
                }
            }
            return this.callFunction(httpEvent, context);
        } catch (Exception e) {
            LOG.error(e.getMessage(), e);
            throw new RuntimeException(e);
        }
    }
}

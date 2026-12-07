package tech.rsqn.useful.things.lambda;

import com.amazonaws.services.lambda.runtime.ClientContext;
import com.amazonaws.services.lambda.runtime.CognitoIdentity;
import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.LambdaLogger;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import org.testng.Assert;
import org.testng.annotations.Test;
import tech.rsqn.useful.things.lambda.model.ApiGatewayResponse;
import tech.rsqn.useful.things.lambda.model.HttpRequestDto;
import tech.rsqn.useful.things.lambda.model.HttpResponseDto;

import java.util.HashMap;
import java.util.Map;

/**
 * Regression: lazy context must not be built from only the first requested handler
 * (Ident /health warm → /token NoSuchBean).
 */
public class AbstractLambdaFunctionRouterContextTest {

    @Test
    public void lazyBootRegistersAllMappedHandlersNotOnlyFirstPath() {
        TestRouter router = new TestRouter();

        ApiGatewayResponse health = router.handleRequest(event("GET", "/health"), dummyContext());
        Assert.assertEquals(health.getStatusCode(), 200);
        Assert.assertTrue(health.getBody().contains("healthy"));

        // Previously: AnnotationConfigApplicationContext(HealthHandler.class) only → NoSuchBean here.
        ApiGatewayResponse token = router.handleRequest(event("POST", "/token"), dummyContext());
        Assert.assertEquals(token.getStatusCode(), 200);
        Assert.assertTrue(token.getBody().contains("access_token"));

        Assert.assertTrue(router.getApplicationContextForTests().containsBeanDefinition(
                HealthHandler.class.getName())
                || router.getApplicationContextForTests().getBeanNamesForType(HealthHandler.class).length > 0);
        Assert.assertTrue(router.getApplicationContextForTests().getBeanNamesForType(TokenHandler.class).length > 0);
    }

    @Test
    public void rootConfigurationBootProvidesSharedCollaborators() {
        RootConfigRouter router = new RootConfigRouter();

        ApiGatewayResponse health = router.handleRequest(event("GET", "/health"), dummyContext());
        Assert.assertEquals(health.getStatusCode(), 200);

        ApiGatewayResponse token = router.handleRequest(event("POST", "/token"), dummyContext());
        Assert.assertEquals(token.getStatusCode(), 200);
        Assert.assertTrue(token.getBody().contains("shared-ok"));
    }

    private static APIGatewayV2HTTPEvent event(String method, String path) {
        APIGatewayV2HTTPEvent e = new APIGatewayV2HTTPEvent();
        e.setRawPath(path);
        e.setHeaders(new HashMap<>());
        APIGatewayV2HTTPEvent.RequestContext ctx = new APIGatewayV2HTTPEvent.RequestContext();
        APIGatewayV2HTTPEvent.RequestContext.Http http = new APIGatewayV2HTTPEvent.RequestContext.Http();
        http.setMethod(method);
        http.setPath(path);
        ctx.setHttp(http);
        e.setRequestContext(ctx);
        return e;
    }

    private static Context dummyContext() {
        return new Context() {
            @Override
            public String getAwsRequestId() {
                return "test";
            }

            @Override
            public String getLogGroupName() {
                return "test";
            }

            @Override
            public String getLogStreamName() {
                return "test";
            }

            @Override
            public String getFunctionName() {
                return "test";
            }

            @Override
            public String getFunctionVersion() {
                return "1";
            }

            @Override
            public String getInvokedFunctionArn() {
                return "arn:test";
            }

            @Override
            public CognitoIdentity getIdentity() {
                return null;
            }

            @Override
            public ClientContext getClientContext() {
                return null;
            }

            @Override
            public int getRemainingTimeInMillis() {
                return 30_000;
            }

            @Override
            public int getMemoryLimitInMB() {
                return 512;
            }

            @Override
            public LambdaLogger getLogger() {
                return new LambdaLogger() {
                    @Override
                    public void log(String message) {
                    }

                    @Override
                    public void log(byte[] message) {
                    }
                };
            }
        };
    }

    /** Default getSpringConfigurationClasses() → all mapped handler classes. */
    static class TestRouter extends AbstractLambdaFunctionRouter {
        private final Map<String, Class> mappings = new HashMap<>();

        TestRouter() {
            mappings.put("/health", HealthHandler.class);
            mappings.put("/token", TokenHandler.class);
        }

        @Override
        protected Map<String, Class> getMappings() {
            return mappings;
        }
    }

    /** Boot from a root @Configuration (Application-shaped) that wires shared deps. */
    static class RootConfigRouter extends AbstractLambdaFunctionRouter {
        private final Map<String, Class> mappings = new HashMap<>();

        RootConfigRouter() {
            mappings.put("/health", CollaboratingHealthHandler.class);
            mappings.put("/token", CollaboratingTokenHandler.class);
        }

        @Override
        protected Map<String, Class> getMappings() {
            return mappings;
        }

        @Override
        protected Class<?>[] getSpringConfigurationClasses() {
            return new Class<?>[]{RootConfig.class};
        }
    }

    @Component("healthHandler")
    public static class HealthHandler extends AbstractHttpFunction<Object, HttpResponseDto> {
        @Override
        public HttpResponseDto handle(HttpRequestDto dto, Object c) {
            return new HttpResponseDto().ok(Map.of("message", "healthy"));
        }
    }

    @Component("tokenHandler")
    public static class TokenHandler extends AbstractHttpFunction<Object, HttpResponseDto> {
        @Override
        public HttpResponseDto handle(HttpRequestDto dto, Object c) {
            return new HttpResponseDto().ok(Map.of("access_token", "t"));
        }
    }

    @Configuration
    public static class RootConfig {
        @Bean
        SharedMarker sharedMarker() {
            return new SharedMarker();
        }

        @Bean
        CollaboratingHealthHandler collaboratingHealthHandler() {
            return new CollaboratingHealthHandler();
        }

        @Bean
        CollaboratingTokenHandler collaboratingTokenHandler(SharedMarker marker) {
            CollaboratingTokenHandler h = new CollaboratingTokenHandler();
            h.setMarker(marker);
            return h;
        }
    }

    public static class SharedMarker {
    }

    public static class CollaboratingHealthHandler extends AbstractHttpFunction<Object, HttpResponseDto> {
        @Override
        public HttpResponseDto handle(HttpRequestDto dto, Object c) {
            return new HttpResponseDto().ok(Map.of("message", "healthy"));
        }
    }

    public static class CollaboratingTokenHandler extends AbstractHttpFunction<Object, HttpResponseDto> {
        private SharedMarker marker;

        public void setMarker(SharedMarker marker) {
            this.marker = marker;
        }

        @Autowired(required = false)
        public void autowireMarker(SharedMarker marker) {
            this.marker = marker;
        }

        @Override
        public HttpResponseDto handle(HttpRequestDto dto, Object c) {
            Assert.assertNotNull(marker, "shared collaborator must be in context");
            return new HttpResponseDto().ok(Map.of("access_token", "shared-ok"));
        }
    }
}

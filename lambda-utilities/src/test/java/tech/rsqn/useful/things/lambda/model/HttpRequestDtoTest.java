package tech.rsqn.useful.things.lambda.model;

import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * API Gateway HTTP API often leaves {@code queryStringParameters} null on POST with only a
 * form body. {@link HttpRequestDto#getParameter} must not NPE and must read urlencoded body params.
 */
public class HttpRequestDtoTest {

    @Test
    public void getParameter_nullQueryString_readsUrlEncodedFormBody() {
        HttpRequestDto req = new HttpRequestDto();
        req.setHttpMethod("POST");
        req.setRawPath("/token");
        req.setQueryStringParameters(null);
        Map<String, String> headers = new HashMap<>();
        headers.put("content-type", "application/x-www-form-urlencoded");
        req.setHeaders(headers);
        req.setBody("grant_type=client_credentials&client_id=fred&client_secret=secret"
                + "&audience=https%3A%2F%2Fexample.execute-api.us-east-1.amazonaws.com&scope=openid");

        Assert.assertEquals(req.getParameter("grant_type"), "client_credentials");
        Assert.assertEquals(req.getParameter("client_id"), "fred");
        Assert.assertEquals(req.getParameter("client_secret"), "secret");
        Assert.assertEquals(req.getParameter("audience"),
                "https://example.execute-api.us-east-1.amazonaws.com");
        Assert.assertEquals(req.getParameter("scope"), "openid");
        Assert.assertNull(req.getParameter("missing"));
    }

    @Test
    public void getParameter_prefersFormBodyOverQueryWhenUrlEncoded() {
        HttpRequestDto req = new HttpRequestDto();
        req.setHttpMethod("POST");
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
        req.setHeaders(headers);
        Map<String, String> qs = new HashMap<>();
        qs.put("client_id", "from-query");
        req.setQueryStringParameters(qs);
        req.setBody("client_id=from-body");

        Assert.assertEquals(req.getParameter("client_id"), "from-body");
    }

    @Test
    public void getParameter_readsQueryWhenFormOmitsKey() {
        HttpRequestDto req = new HttpRequestDto();
        req.setHttpMethod("POST");
        Map<String, String> headers = new HashMap<>();
        headers.put("content-type", "application/x-www-form-urlencoded");
        req.setHeaders(headers);
        Map<String, String> qs = new HashMap<>();
        qs.put("state", "abc");
        req.setQueryStringParameters(qs);
        req.setBody("grant_type=authorization_code");

        Assert.assertEquals(req.getParameter("grant_type"), "authorization_code");
        Assert.assertEquals(req.getParameter("state"), "abc");
    }

    @Test
    public void getParameter_nullQueryWithoutForm_returnsNull() {
        HttpRequestDto req = new HttpRequestDto();
        req.setQueryStringParameters(null);
        req.setHeaders(null);
        req.setBody(null);

        Assert.assertNull(req.getParameter("anything"));
    }

    @Test
    public void getHeader_nullHeaders_doesNotThrow() {
        HttpRequestDto req = new HttpRequestDto();
        req.setHeaders(null);
        Assert.assertNull(req.getHeader("Content-Type"));
    }

    @Test
    public void with_nullMapsFromApiGateway_coalescedToEmpty() {
        APIGatewayV2HTTPEvent evt = new APIGatewayV2HTTPEvent();
        evt.setRawPath("/token");
        evt.setHeaders(null);
        evt.setQueryStringParameters(null);
        evt.setPathParameters(null);
        evt.setStageVariables(null);
        APIGatewayV2HTTPEvent.RequestContext ctx = new APIGatewayV2HTTPEvent.RequestContext();
        APIGatewayV2HTTPEvent.RequestContext.Http http = new APIGatewayV2HTTPEvent.RequestContext.Http();
        http.setMethod("POST");
        http.setPath("/token");
        ctx.setHttp(http);
        evt.setRequestContext(ctx);
        evt.setBody("grant_type=client_credentials&client_id=fred");
        Map<String, String> headers = new HashMap<>();
        headers.put("content-type", "application/x-www-form-urlencoded");
        evt.setHeaders(headers);

        HttpRequestDto req = new HttpRequestDto().with(evt);

        Assert.assertNotNull(req.getQueryStringParameters());
        Assert.assertTrue(req.getQueryStringParameters().isEmpty());
        Assert.assertEquals(req.getParameter("grant_type"), "client_credentials");
        Assert.assertEquals(req.getParameter("client_id"), "fred");
    }

    @Test
    public void with_base64FormBody_nullQuery_getParameterReadsFields() {
        String form = "grant_type=client_credentials&client_id=fred&client_secret=secret";
        APIGatewayV2HTTPEvent evt = new APIGatewayV2HTTPEvent();
        evt.setRawPath("/token");
        evt.setQueryStringParameters(null);
        evt.setIsBase64Encoded(true);
        evt.setBody(Base64.getEncoder().encodeToString(form.getBytes(StandardCharsets.UTF_8)));
        Map<String, String> headers = new HashMap<>();
        headers.put("content-type", "application/x-www-form-urlencoded");
        evt.setHeaders(headers);
        APIGatewayV2HTTPEvent.RequestContext ctx = new APIGatewayV2HTTPEvent.RequestContext();
        APIGatewayV2HTTPEvent.RequestContext.Http http = new APIGatewayV2HTTPEvent.RequestContext.Http();
        http.setMethod("POST");
        http.setPath("/token");
        ctx.setHttp(http);
        evt.setRequestContext(ctx);

        HttpRequestDto req = new HttpRequestDto().with(evt);

        Assert.assertFalse(req.getIsBase64Encoded());
        Assert.assertEquals(req.getBody(), form);
        Assert.assertEquals(req.getParameter("grant_type"), "client_credentials");
        Assert.assertEquals(req.getParameter("client_id"), "fred");
        Assert.assertEquals(req.getParameter("client_secret"), "secret");
    }
}

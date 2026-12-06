package tech.rsqn.useful.things.lambda.model;

import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import org.springframework.beans.BeanUtils;
import org.springframework.util.StringUtils;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class HttpRequestDto {
    private static final String FORM_URLENCODED = "application/x-www-form-urlencoded";

    private String resource;
    private String path;
    private String httpMethod;
    private Map<String, String> headers = new HashMap<>();
    private Map<String, String> queryStringParameters = new HashMap<>();
    private Map<String, String> pathParameters = new HashMap<>();
    private Map<String, String> stageVariables = new HashMap<>();
    private String Body;
    private boolean isBase64Encoded;
    private List<String> cookies;

    private String version;
    private String routeKey;
    private String rawPath;
    private String rawQueryString;



    public HttpRequestDto with(APIGatewayV2HTTPEvent evt) {
        BeanUtils.copyProperties(evt,this);
        path = evt.getRawPath();
        httpMethod = evt.getRequestContext().getHttp().getMethod();
        // API Gateway HTTP API often omits/nulls empty maps on POST with no query string.
        headers = emptyIfNull(headers);
        queryStringParameters = emptyIfNull(queryStringParameters);
        pathParameters = emptyIfNull(pathParameters);
        stageVariables = emptyIfNull(stageVariables);
        // HTTP API also base64-encodes form POST bodies; decode so getParameter sees fields.
        if (evt.getIsBase64Encoded() && Body != null) {
            Body = new String(Base64.getDecoder().decode(Body), StandardCharsets.UTF_8);
            isBase64Encoded = false;
        }
        return this;
    }

    /**
     * Resolve a named request parameter. When Content-Type is
     * {@code application/x-www-form-urlencoded} (typical OAuth {@code POST /token}),
     * form body values are preferred over the query string. Null query/header maps
     * from API Gateway are treated as empty.
     */
    public String getParameter(String key) {
        if (key == null) {
            return null;
        }
        if (isUrlEncodedFormContentType()) {
            String fromBody = getFormParameter(key);
            if (StringUtils.hasText(fromBody)) {
                return fromBody;
            }
        }
        Map<String, String> qs = queryStringParameters;
        if (qs != null) {
            String s = qs.get(key);
            if (StringUtils.hasText(s)) {
                return s;
            }
        }
        return null;
    }

    public String getHeader(String key) {
        if (key == null || headers == null) {
            return null;
        }
        String s = headers.get(key);
        if (StringUtils.hasText(s)) {
            return s;
        }
        return null;
    }


    public String getResource() {
        return resource;
    }

    public void setResource(String resource) {
        this.resource = resource;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public String getHttpMethod() {
        return httpMethod;
    }

    public void setHttpMethod(String httpMethod) {
        this.httpMethod = httpMethod;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    public void setHeaders(Map<String, String> headers) {
        this.headers = headers;
    }

    public Map<String, String> getQueryStringParameters() {
        return queryStringParameters;
    }

    public void setQueryStringParameters(Map<String, String> queryStringParameters) {
        this.queryStringParameters = queryStringParameters;
    }

    public Map<String, String> getPathParameters() {
        return pathParameters;
    }

    public void setPathParameters(Map<String, String> pathParameters) {
        this.pathParameters = pathParameters;
    }

    public Map<String, String> getStageVariables() {
        return stageVariables;
    }

    public void setStageVariables(Map<String, String> stageVariables) {
        this.stageVariables = stageVariables;
    }

    public String getBody() {
        return Body;
    }

    public void setBody(String body) {
        Body = body;
    }

    public boolean getIsBase64Encoded() {
        return isBase64Encoded;
    }

    public void setIsBase64Encoded(boolean isBase64Encoded) {
        this.isBase64Encoded = isBase64Encoded;
    }

    public List<String> getCookies() {
        return cookies;
    }

    public void setCookies(List<String> cookies) {
        this.cookies = cookies;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public String getRouteKey() {
        return routeKey;
    }

    public void setRouteKey(String routeKey) {
        this.routeKey = routeKey;
    }

    public String getRawPath() {
        return rawPath;
    }

    public void setRawPath(String rawPath) {
        this.rawPath = rawPath;
    }

    public String getRawQueryString() {
        return rawQueryString;
    }

    public void setRawQueryString(String rawQueryString) {
        this.rawQueryString = rawQueryString;
    }

    private boolean isUrlEncodedFormContentType() {
        String contentType = findHeaderIgnoreCase("Content-Type");
        if (!StringUtils.hasText(contentType)) {
            return false;
        }
        String mediaType = contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        return FORM_URLENCODED.equals(mediaType);
    }

    private String findHeaderIgnoreCase(String name) {
        if (headers == null || name == null) {
            return null;
        }
        String direct = headers.get(name);
        if (StringUtils.hasText(direct)) {
            return direct;
        }
        for (Map.Entry<String, String> e : headers.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(name)) {
                return e.getValue();
            }
        }
        return null;
    }

    private String getFormParameter(String key) {
        Map<String, String> form = parseFormBody(Body);
        String value = form.get(key);
        return StringUtils.hasText(value) ? value : null;
    }

    static Map<String, String> parseFormBody(String body) {
        if (!StringUtils.hasText(body)) {
            return Collections.emptyMap();
        }
        Map<String, String> map = new HashMap<>();
        for (String pair : body.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int i = pair.indexOf('=');
            if (i < 0) {
                map.put(urlDecode(pair), "");
            } else {
                map.put(urlDecode(pair.substring(0, i)), urlDecode(pair.substring(i + 1)));
            }
        }
        return map;
    }

    private static String urlDecode(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }

    private static Map<String, String> emptyIfNull(Map<String, String> map) {
        return map == null ? new HashMap<>() : map;
    }

    @Override
    public String toString() {
        return "HttpRequestDto{" +
                "resource='" + resource + '\'' +
                ", path='" + path + '\'' +
                ", httpMethod='" + httpMethod + '\'' +
                ", headers=" + headers +
                ", queryStringParameters=" + queryStringParameters +
                ", pathParameters=" + pathParameters +
                ", stageVariables=" + stageVariables +
                ", Body='" + Body + '\'' +
                ", isBase64Encoded=" + isBase64Encoded +
                ", cookies=" + cookies +
                ", version='" + version + '\'' +
                ", routeKey='" + routeKey + '\'' +
                ", rawPath='" + rawPath + '\'' +
                ", rawQueryString='" + rawQueryString + '\'' +
                '}';
    }
}

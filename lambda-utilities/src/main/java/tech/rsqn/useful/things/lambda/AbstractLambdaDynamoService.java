package tech.rsqn.useful.things.lambda;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClientBuilder;

import java.net.URI;


/**
 * HTTP Lambda function with a DynamoDB client pair.
 * <p>
 * API break in 1.0.103: AWS SDK v1 {@code AmazonDynamoDB}/{@code DynamoDBMapper}
 * replaced with SDK v2 {@link DynamoDbClient}/{@link DynamoDbEnhancedClient}.
 * Subclasses that used {@code mapper} must switch to {@link #enhancedClient}
 * (Enhanced Client tables/schemas), not DynamoDBMapper annotations.
 */
@Component
public abstract class AbstractLambdaDynamoService<C, R> extends AbstractHttpFunction<C, R> {
    private static final Logger LOG = LoggerFactory.getLogger(AbstractLambdaDynamoService.class);

    protected DynamoDbClient dynamodb = null;
    protected DynamoDbEnhancedClient enhancedClient = null;
    private String region = null;
    private String endpoint = null;

    public AbstractLambdaDynamoService() {
        region = System.getProperty("dynamo.region");
        endpoint = System.getProperty("dynamo.endpoint");
        initClients();
    }

    public String getRegion() {
        return region;
    }

    public void setRegion(String region) {
        this.region = region;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public DynamoDbClient getDynamodb() {
        return dynamodb;
    }

    public void setDynamodb(DynamoDbClient dynamodb) {
        this.dynamodb = dynamodb;
    }

    public DynamoDbEnhancedClient getEnhancedClient() {
        return enhancedClient;
    }

    public void setEnhancedClient(DynamoDbEnhancedClient enhancedClient) {
        this.enhancedClient = enhancedClient;
    }

    protected void initClients() {
        Region r = Region.AP_SOUTHEAST_2;
        if (region != null && region.length() > 0) {
            r = Region.of(region);
        }

        DynamoDbClientBuilder builder = DynamoDbClient.builder().region(r);
        if (endpoint != null && endpoint.length() > 0) {
            LOG.info("Using DynamoDB endpoint override {}", endpoint);
            builder.endpointOverride(URI.create(endpoint));
        }
        dynamodb = builder.build();
        enhancedClient = DynamoDbEnhancedClient.builder().dynamoDbClient(dynamodb).build();
    }

}

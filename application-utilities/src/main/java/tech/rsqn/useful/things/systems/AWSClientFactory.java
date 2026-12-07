package tech.rsqn.useful.things.systems;

import org.springframework.beans.factory.InitializingBean;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.ssm.SsmClient;


/**
 * Factory for AWS SDK v2 clients.
 * <p>
 * API break in 1.0.103: returns {@link S3Client}/{@link SsmClient} instead of
 * AWS SDK v1 {@code AmazonS3Client}/{@code AWSSimpleSystemsManagementClient}.
 */
public class AWSClientFactory implements InitializingBean {

    private String accessKey;
    private String secretKey;
    private String region;


    public String getAccessKey() {
        return accessKey;
    }

    public void setAccessKey(String accessKey) {
        this.accessKey = accessKey;
    }

    public String getSecretKey() {
        return secretKey;
    }

    public void setSecretKey(String secretKey) {
        this.secretKey = secretKey;
    }

    public String getRegion() {
        return region;
    }

    public void setRegion(String region) {
        this.region = region;
    }

    public S3Client s3Client() {
        return S3Client.builder()
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKey, secretKey)))
                .region(resolveRegion())
                .build();
    }

    public SsmClient systemsManagementClient() {
        return SsmClient.builder()
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKey, secretKey)))
                .region(resolveRegion())
                .build();
    }

    private Region resolveRegion() {
        if (region != null && region.length() > 0) {
            return Region.of(region);
        }
        return Region.AP_SOUTHEAST_2;
    }

    @Override
    public void afterPropertiesSet() throws Exception {

    }
}

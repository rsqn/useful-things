package tech.rsqn.useful.things.storage;

import org.apache.commons.io.IOUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.http.apache.ApacheHttpClient;
import software.amazon.awssdk.http.apache.ProxyConfiguration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

import java.io.IOException;
import java.io.StringWriter;
import java.net.URI;

/**
 * Reads an S3 object into a String.
 * <p>
 * API break in 1.0.103: uses AWS SDK v2 {@link S3Client}.
 */
public class S3ObjectRetriever {

    private Logger LOG = LoggerFactory.getLogger(getClass());
    private S3Client s3Client;
    private String region = null;

    public String getRegion() {
        return region;
    }

    public void setRegion(String region) {
        this.region = region;
    }

    public S3Client getS3Client() {
        return s3Client;
    }

    public void setS3Client(S3Client s3Client) {
        this.s3Client = s3Client;
    }

    public String getS3Object(String bucket, String path, String encoding) {

        LOG.info("Preparing to retrieve an object from S3 bucket: " + bucket);
        connect();
        LOG.info("Established connection with S3.");

        if (bucket.equalsIgnoreCase("root")) {
            bucket = "";
        }

        try {
            LOG.info("Retrieving an object from S3.");
            ResponseInputStream<GetObjectResponse> s3ObjectInputStream = s3Client.getObject(
                    GetObjectRequest.builder().bucket(bucket).key(path).build());
            LOG.info("Object Retrieved Successfully from S3");

            StringWriter writer = new StringWriter();
            try {
                IOUtils.copy(s3ObjectInputStream, writer, encoding);
                return writer.toString();
            } catch (IOException e) {
                LOG.error("IO Error: " + e.getMessage());
            } finally {
                IOUtils.closeQuietly(s3ObjectInputStream);
            }

        } catch (AwsServiceException ase) {
            LOG.error("Caught an AwsServiceException.");
            LOG.error("Error Message:    " + ase.getMessage());
            LOG.error("HTTP Status Code: " + ase.statusCode());
            LOG.error("AWS Error Code:   " + ase.awsErrorDetails().errorCode());
            LOG.error("Request ID:       " + ase.requestId());
        } catch (SdkClientException ace) {
            LOG.error("Caught an SdkClientException.");
            LOG.error("Error Message: " + ace.getMessage());
        }
        return null;
    }

    private void connect() {
        if (s3Client != null) {
            return;
        }

        S3ClientBuilder builder = S3Client.builder();

        if (System.getProperty("proxyHost") != null) {
            String proxyHost = System.getProperty("proxyHost");
            String proxyPort = System.getProperty("proxyPort");
            LOG.info("Connecting with proxy to s3 via " + proxyHost + ":" + proxyPort);
            builder.httpClient(
                    ApacheHttpClient.builder()
                            .proxyConfiguration(ProxyConfiguration.builder()
                                    .endpoint(URI.create("http://" + proxyHost + ":" + proxyPort))
                                    .build())
                            .build());
        }

        if (region != null) {
            builder.region(Region.of(region));
        }

        s3Client = builder.build();
    }
}

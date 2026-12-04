package tech.rsqn.useful.things.storage;

import org.apache.commons.io.IOUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.ObjectCannedACL;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * File handle backed by S3.
 * <p>
 * API break in 1.0.103: uses AWS SDK v2 {@link S3Client} and
 * {@link HeadObjectResponse} instead of v1 {@code AmazonS3}/{@code ObjectMetadata}.
 */
public class S3FileHandle extends FileHandle {
    private transient Logger log = LoggerFactory.getLogger(getClass());

    private transient String bucketName;
    private transient S3Client s3client;
    private HeadObjectResponse objectMetadata;
    private transient String sseCustomerAlgorithm = null;

    private static final String APPLICATION_META = "isx-app-meta-";

    public S3Client getS3client() {
        return s3client;
    }

    public void setS3client(S3Client s3client) {
        this.s3client = s3client;
    }

    public String getBucketName() {
        return bucketName;
    }

    public void setBucketName(String bucketName) {
        this.bucketName = bucketName;
    }

    protected void setSseCustomerAlgorithm(String sseCustomerAlgorithm) {
        this.sseCustomerAlgorithm = sseCustomerAlgorithm;
    }

    protected void setObjectMetadata(HeadObjectResponse objectMetadata) {
        this.objectMetadata = objectMetadata;
    }


    private String getFullPath() {
        if (getResourcePath() != null) {
            return getResourcePath() + "/" + getUid();
        } else {
            return getUid();
        }
    }

    @Override
    public String getMimeType() {
        if (super.getMimeType() == null && objectMetadata != null) {
            super.setMimeType(objectMetadata.contentType());
        }
        return super.getMimeType();
    }

    @Override
    public long getLength() {
        if (super.getLength() > 0) {
            return super.getLength();
        }
        if (objectMetadata != null && objectMetadata.contentLength() != null) {
            super.setLength(objectMetadata.contentLength());
            return objectMetadata.contentLength();
        }
        return 0;
    }

    @Override
    public void delete() {
        DeleteObjectRequest request = DeleteObjectRequest.builder()
                .bucket(bucketName)
                .key(getUid())
                .build();
        s3client.deleteObject(request);
    }

    private HeadObjectResponse requestMetadata(String bucketName, String uid) {
        return s3client.headObject(HeadObjectRequest.builder()
                .bucket(bucketName)
                .key(uid)
                .build());
    }

    @Override
    public long streamIn(InputStream is) {
        Map<String, String> userMetadata = new HashMap<>();
        userMetadata.put("name", getName());
        userMetadata.put("mimeType", getMimeType());

        PutObjectRequest.Builder requestBuilder = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(getFullPath())
                .contentType(getMimeType())
                .metadata(userMetadata)
                .acl(ObjectCannedACL.BUCKET_OWNER_FULL_CONTROL);

        if (sseCustomerAlgorithm != null) {
            // retained for API compatibility; SSE-C wiring deferred
        }

        RequestBody body;
        if (getLength() > 0) {
            body = RequestBody.fromInputStream(is, getLength());
        } else {
            try {
                body = RequestBody.fromBytes(IOUtils.toByteArray(is));
            } catch (IOException e) {
                throw new RuntimeException("Exception reading stream for S3 put " + e.getMessage(), e);
            }
        }

        PutObjectResponse result = s3client.putObject(requestBuilder.build(), body);
        log.debug("putObject result " + result);

        HeadObjectResponse metaLoaded = this.requestMetadata(bucketName, getFullPath());
        this.objectMetadata = metaLoaded;

        return metaLoaded.contentLength() != null ? metaLoaded.contentLength() : 0;
    }

    @Override
    public InputStream asInputStream() {
        ResponseInputStream<GetObjectResponse> obj = s3client.getObject(
                GetObjectRequest.builder().bucket(bucketName).key(getFullPath()).build());
        return obj;
    }

    @Override
    public long streamOut(OutputStream os) {
        try {
            long ret = IOUtils.copy(asInputStream(), os);
            return ret;
        } catch (IOException e) {
            throw new RuntimeException("Exception copying stream " + e.getMessage(), e);
        }
    }

    public Map<String, String> getUserDefinedMeta() {
        Map<String, String> meta = new HashMap<>();
        if (objectMetadata != null && objectMetadata.metadata() != null) {
            for (String key : objectMetadata.metadata().keySet()) {
                meta.put(APPLICATION_META + key, objectMetadata.metadata().get(key));
            }
        }
        return meta;
    }

    public Map<String, String> getS3Meta() {
        Map<String, String> meta = new HashMap<>();
        return meta;
    }

    @Override
    public Map<String, String> getMeta() {
        Map<String, String> meta = new HashMap<>();
        meta.putAll(getUserDefinedMeta());
        meta.putAll(getS3Meta());
        return meta;
    }

}

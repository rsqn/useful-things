package tech.rsqn.useful.things.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.apache.ApacheHttpClient;
import software.amazon.awssdk.http.apache.ProxyConfiguration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ObjectCannedACL;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.paginators.ListObjectsV2Iterable;

import java.net.URI;
import java.util.UUID;

/**
 * FileRecordService implementation on S3.
 * <p>
 * API break in 1.0.103: uses AWS SDK v2 {@link S3Client}.
 */
public class S3FileRecordService implements FileRecordService {
    private Logger LOG = LoggerFactory.getLogger(getClass());

    private S3Client s3c;
    private String defaultPath = null;
    private String bucketName = null;
    private String regionName = null;
    private String accessKey = null;
    private String accessSecret = null;

    public S3FileRecordService() {
    }

    public String getBucketName() {
        return bucketName;
    }

    public void setBucketName(String bucket) {
        if (bucket.startsWith("s3://")) {
            bucket = bucket.substring(5);
        }
        this.bucketName = bucket;
    }

    public String getRegionName() {
        return regionName;
    }

    public void setRegionName(String region) {
        this.regionName = region;
    }

    public String getAccessKey() {
        return accessKey;
    }

    public void setAccessKey(String key) {
        this.accessKey = key;
    }

    public String getAccessSecret() {
        return accessSecret;
    }

    public void setAccessSecret(String secret) {
        this.accessSecret = secret;
    }

    public S3Client getClient() {
        return s3c;
    }

    public void setClient(S3Client s3c) {
        this.s3c = s3c;
    }

    public String getDefaultPath() {
        return defaultPath;
    }

    public void setDefaultPath(String defaultPath) {
        this.defaultPath = defaultPath;
    }

    @Override
    public String toString() {
        return String.format("S3FileRecordService(%s)", bucketName);
    }

    public void connect() {
        // make sure we're given bucket name before proceeding
        if (bucketName == null) {
            throw new IllegalArgumentException("Property 'bucketName' must be set for S3FileRecordService");
        }

        S3ClientBuilder builder = S3Client.builder();

        if (System.getProperty("proxyHost") != null) {
            String proxyHost = System.getProperty("proxyHost");
            String proxyPort = System.getProperty("proxyPort");
            LOG.info("Will proxy to s3 via " + proxyHost + ":" + proxyPort);
            builder.httpClient(
                    ApacheHttpClient.builder()
                            .proxyConfiguration(ProxyConfiguration.builder()
                                    .endpoint(URI.create("http://" + proxyHost + ":" + proxyPort))
                                    .build())
                            .build());
        }
        if (this.accessSecret != null && this.accessKey != null) {
            builder.credentialsProvider(
                    StaticCredentialsProvider.create(
                            AwsBasicCredentials.create(this.accessKey, this.accessSecret)));
        }
        if (this.regionName != null) {
            builder.region(Region.of(this.regionName));
        }
        s3c = builder.build();
    }

    private HeadObjectResponse requestMetadata(String bucketName, String uid) {
        return s3c.headObject(HeadObjectRequest.builder()
                .bucket(bucketName)
                .key(uid)
                .build());
    }

    private String getFullPath(String path, String uid) {
        if (path != null) {
            return path + "/" + uid;
        } else {
            return uid;
        }
    }


    @Override
    public FileHandle createNew(String name, String mimeType) {
        S3FileHandle handle = new S3FileHandle();
        handle.setUid(UUID.randomUUID().toString());
        handle.setName(name);
        handle.setMimeType(mimeType);
        handle.setBucketName(bucketName);
        handle.setS3client(s3c);
        handle.setResourcePath(defaultPath);
        return handle;
    }

    @Override
    public boolean exists(String uid) {
        return exists(defaultPath, uid);
    }

    @Override
    public boolean exists(String path, String uid) {
        try {
            this.requestMetadata(bucketName, getFullPath(path, uid));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public FileHandle getByUid(String uid) {
        return getByUidAndPath(defaultPath, uid);
    }

    public FileHandle getByUidAndPath(String path, String uid) {
        HeadObjectResponse meta;

        try {
            meta = this.requestMetadata(bucketName, getFullPath(path, uid));
        } catch (Exception e) {
            LOG.error("Unable to request meta data for path: " + path + ", uid: " + uid + ", error:" + e.getMessage(), e);
            return null;
        }
        if (meta == null) {
            LOG.error("Unable to request meta data for path: " + path + ", uid: " + uid);
            return null;
        }

        S3FileHandle handle = new S3FileHandle();
        handle.setObjectMetadata(meta);
        handle.setUid(uid);
        if (meta.metadata() != null) {
            handle.setName(meta.metadata().get("name"));
        }
        handle.setMimeType(meta.contentType());
        handle.setResourcePath(path);
        handle.setBucketName(bucketName);
        handle.setS3client(s3c);

        return handle;

    }

    @Override
    public void getAllByPath(String path, FileIterator fileIterator) {
        try {
            ListObjectsV2Iterable pages = s3c.listObjectsV2Paginator(
                    ListObjectsV2Request.builder().bucket(bucketName).prefix(path).build());
            for (S3Object summary : pages.contents()) {
                if (summary.size() == null || summary.size() <= 0) {
                    LOG.info("Skipping empty key {}", summary.key());
                    continue;
                }
                FileHandle fileHandle = getByUid(summary.key());
                if (!fileIterator.onfileHandle(fileHandle)) {
                    return;
                }
            }
        } catch (Exception e) {
            LOG.error("Failed to list S3 bucket {} content - {}", bucketName, e.toString());
        }
    }

    @Override
    public void getAll(FileIterator fileIterator) {
        getAllByPath(defaultPath, fileIterator);
    }

    @Override
    public void copy(String fromUid, String toUid) {
        copyTo(fromUid, this, toUid);
    }

    @Override
    public void copyTo(String fromUid, FileRecordService toSrv, String toUid) {
        // The copy operation is performed by the destination [toSrv] service since it is
        // expected to have credentials for the target bucket access
        if (!(toSrv instanceof S3FileRecordService)) {
            throw new IllegalArgumentException("Destination service must be instance of S3FileRecordService");
        }

        S3FileRecordService dst = (S3FileRecordService) toSrv;
        CopyObjectRequest copyObjRequest = CopyObjectRequest.builder()
                .sourceBucket(bucketName)
                .sourceKey(fromUid)
                .destinationBucket(dst.getBucketName())
                .destinationKey(toUid)
                .acl(ObjectCannedACL.BUCKET_OWNER_FULL_CONTROL)
                .build();
        dst.getClient().copyObject(copyObjRequest);
    }
}

package com.example.dam.storage;

import com.example.dam.DamProperties;
import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * Blob storage behind short-lived signed URLs: the client uploads the file straight to storage,
 * never through the Asset API. Same idea as AEM's direct binary upload; here an S3-compatible store
 * stands in for Adobe's cloud storage.
 */
@Component
public class BlobStorage {
    private final S3Client s3;
    private final S3Presigner presigner;
    private final String bucket;
    private final Duration urlTtl;

    public BlobStorage(DamProperties props) {
        var cfg = props.storage();
        var creds = StaticCredentialsProvider.create(AwsBasicCredentials.create("demo", "demo"));
        var endpoint = URI.create(cfg.endpoint());
        this.s3 = S3Client.builder().endpointOverride(endpoint).region(Region.of(cfg.region()))
                .credentialsProvider(creds).forcePathStyle(true).build();
        this.presigner = S3Presigner.builder().endpointOverride(endpoint).region(Region.of(cfg.region()))
                .credentialsProvider(creds)
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build()).build();
        this.bucket = cfg.bucket();
        this.urlTtl = Duration.ofMinutes(cfg.uploadUrlMinutes());
    }

    public String uploadUrl(String key, String contentType) {
        var put = PutObjectRequest.builder().bucket(bucket).key(key).contentType(contentType).build();
        return presigner.presignPutObject(PutObjectPresignRequest.builder().signatureDuration(urlTtl).putObjectRequest(put).build())
                .url().toString();
    }

    public String downloadUrl(String key) {
        var get = GetObjectRequest.builder().bucket(bucket).key(key).build();
        return presigner.presignGetObject(GetObjectPresignRequest.builder().signatureDuration(urlTtl).getObjectRequest(get).build())
                .url().toString();
    }

    /** Size of the stored object, or empty if the client has not uploaded it. */
    public Optional<Long> size(String key) {
        try {
            return Optional.of(s3.headObject(HeadObjectRequest.builder().bucket(bucket).key(key).build()).contentLength());
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (S3Exception e) {
            if (e.statusCode() == 404) return Optional.empty();
            throw e;
        }
    }

    public void delete(String key) {
        s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
    }
}

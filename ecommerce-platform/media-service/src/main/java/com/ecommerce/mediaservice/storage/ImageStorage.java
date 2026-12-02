package com.ecommerce.mediaservice.storage;

import com.ecommerce.mediaservice.exception.MediaNotFoundException;
import com.ecommerce.mediaservice.exception.ServiceUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.util.Arrays;
import java.util.Objects;

// Stores image files in the bucket. Storage errors become 503 (ServiceUnavailableException).
@Component
public class ImageStorage {

    private final S3Client s3Client;
    private final String bucket;

    public ImageStorage(S3Client s3Client, @Value("${storage.bucket}") String bucket) {
        this.s3Client = s3Client;
        this.bucket = bucket;
    }

    public void put(String key, byte[] content, String contentType) {
        try {
            s3Client.putObject(PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .contentType(contentType)
                    .build(), RequestBody.fromBytes(content));
        } catch (SdkException exception) {
            throw new ServiceUnavailableException("Image storage unavailable", exception);
        }
    }

    public StoredImage get(String key) {
        try {
            ResponseBytes<GetObjectResponse> object = s3Client.getObjectAsBytes(GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .build());
            return new StoredImage(object.asByteArray(), object.response().contentType());
        } catch (NoSuchKeyException exception) {
            throw new MediaNotFoundException();
        } catch (SdkException exception) {
            throw new ServiceUnavailableException("Image storage unavailable", exception);
        }
    }

    // Deleting a key that doesn't exist is not an error (S3 semantics).
    public void delete(String key) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .build());
        } catch (SdkException exception) {
            throw new ServiceUnavailableException("Image storage unavailable", exception);
        }
    }

    // A record compares arrays by reference, so equals/hashCode/toString are written for the array's content
    // (toString prints only the size, never the image bytes).
    public record StoredImage(byte[] content, String contentType) {

        @Override
        public boolean equals(Object other) {
            return other instanceof StoredImage image
                    && Arrays.equals(content, image.content)
                    && Objects.equals(contentType, image.contentType);
        }

        @Override
        public int hashCode() {
            return 31 * Arrays.hashCode(content) + Objects.hashCode(contentType);
        }

        @Override
        public String toString() {
            return "StoredImage[content=" + (content == null ? "null" : content.length + " bytes")
                    + ", contentType=" + contentType + "]";
        }
    }
}

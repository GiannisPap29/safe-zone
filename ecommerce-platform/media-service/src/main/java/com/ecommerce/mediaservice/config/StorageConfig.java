package com.ecommerce.mediaservice.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;

// S3 API client pointed at Cloudflare R2 (ADR-005). Any S3-compatible store works by changing the endpoint.
@Configuration
public class StorageConfig {

    @Bean
    public S3Client s3Client(@Value("${storage.endpoint}") String endpoint,
            @Value("${storage.access-key-id}") String accessKeyId,
            @Value("${storage.secret-access-key}") String secretAccessKey,
            @Value("${storage.region}") String region) {

        return S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKeyId, secretAccessKey)))
                // bucket in the path (https://<endpoint>/<bucket>/<key>), supported by R2 and MinIO
                .forcePathStyle(true)
                // only send/verify checksums when the API requires them; the newer AWS defaults
                // aren't supported by every S3-compatible store
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .build();
    }
}

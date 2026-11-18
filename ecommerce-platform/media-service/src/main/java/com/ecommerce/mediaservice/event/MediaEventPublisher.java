package com.ecommerce.mediaservice.event;

import com.ecommerce.mediaservice.dto.MediaResponse;
import com.ecommerce.mediaservice.model.Media;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

// Publishes IMAGE_UPLOADED and IMAGE_DELETED { mediaId, productId, userId, url } (ADR-006). product-service
// keeps Product.imageUrls in sync from them. The key is the productId (the mediaId for an avatar), so the events
// of one product stay in order.
@Component
public class MediaEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(MediaEventPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String imageUploadedTopic;
    private final String imageDeletedTopic;

    public MediaEventPublisher(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper,
            @Value("${kafka.topics.image-uploaded}") String imageUploadedTopic,
            @Value("${kafka.topics.image-deleted}") String imageDeletedTopic) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.imageUploadedTopic = imageUploadedTopic;
        this.imageDeletedTopic = imageDeletedTopic;
    }

    public void publishImageUploaded(Media media) {
        publish("IMAGE_UPLOADED", imageUploadedTopic, media);
    }

    public void publishImageDeleted(Media media) {
        publish("IMAGE_DELETED", imageDeletedTopic, media);
    }

    // Never throws: the upload or delete has succeeded either way; a failure is only logged.
    private void publish(String event, String topic, Media media) {
        try {
            Map<String, String> body = new LinkedHashMap<>();
            body.put("mediaId", media.getId());
            body.put("productId", media.getProductId());
            body.put("userId", media.getUploadedBy());
            body.put("url", MediaResponse.from(media).getUrl());
            String payload = objectMapper.writeValueAsString(body);
            String key = media.getProductId() != null ? media.getProductId() : media.getId();

            kafkaTemplate.send(topic, key, payload)
                    .whenComplete((result, exception) -> {
                        if (exception != null) {
                            log.error("Failed to publish {} for image {}", event, media.getId(), exception);
                        } else {
                            log.info("Published {} for image {}", event, media.getId());
                        }
                    });
        } catch (JsonProcessingException | RuntimeException exception) {
            log.error("Failed to publish {} for image {}", event, media.getId(), exception);
        }
    }
}

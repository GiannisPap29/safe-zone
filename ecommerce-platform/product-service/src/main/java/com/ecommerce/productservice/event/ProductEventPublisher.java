package com.ecommerce.productservice.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

// Publishes the product events of ADR-006:
// - PRODUCT_CREATED { productId, userId }: media-service writes an audit log line
// - PRODUCT_DELETED { productId }: media-service deletes the product's images
// The payload is plain JSON, so the consumer doesn't depend on this service's Java classes.
@Component
public class ProductEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(ProductEventPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String productCreatedTopic;
    private final String productDeletedTopic;

    public ProductEventPublisher(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper,
            @Value("${kafka.topics.product-created}") String productCreatedTopic,
            @Value("${kafka.topics.product-deleted}") String productDeletedTopic) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.productCreatedTopic = productCreatedTopic;
        this.productDeletedTopic = productDeletedTopic;
    }

    public void publishProductCreated(String productId, String userId) {
        publish("PRODUCT_CREATED", productCreatedTopic, productId, Map.of("productId", productId, "userId", userId));
    }

    public void publishProductDeleted(String productId) {
        publish("PRODUCT_DELETED", productDeletedTopic, productId, Map.of("productId", productId));
    }

    // Never throws: if Kafka is down the product is still saved or deleted, and the failure is only logged.
    private void publish(String event, String topic, String productId, Map<String, String> body) {
        try {
            String payload = objectMapper.writeValueAsString(body);
            kafkaTemplate.send(topic, productId, payload)
                    .whenComplete((result, exception) -> {
                        if (exception != null) {
                            log.error("Failed to publish {} for product {}", event, productId, exception);
                        } else {
                            log.info("Published {} for product {}", event, productId);
                        }
                    });
        } catch (JsonProcessingException | RuntimeException exception) {
            log.error("Failed to publish {} for product {}", event, productId, exception);
        }
    }
}

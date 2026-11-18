package com.ecommerce.mediaservice.event;

import com.ecommerce.mediaservice.service.MediaService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

// Consumes PRODUCT_DELETED { productId } from product-service and deletes that product's images (ADR-006).
@Component
public class ProductDeletedListener {

    private static final Logger log = LoggerFactory.getLogger(ProductDeletedListener.class);

    private final MediaService mediaService;
    private final ObjectMapper objectMapper;

    public ProductDeletedListener(MediaService mediaService, ObjectMapper objectMapper) {
        this.mediaService = mediaService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "${kafka.topics.product-deleted}")
    public void onProductDeleted(String payload) {
        String productId;
        try {
            JsonNode productIdNode = objectMapper.readTree(payload).get("productId");
            productId = productIdNode == null ? null : productIdNode.asText();
        } catch (JsonProcessingException exception) {
            log.error("Ignoring malformed PRODUCT_DELETED message: {}", payload);
            return;
        }
        if (productId == null || productId.isBlank()) {
            log.error("Ignoring PRODUCT_DELETED message without productId: {}", payload);
            return;
        }

        // If storage or the database fails, the exception makes Kafka retry the message
        mediaService.deleteAllForProduct(productId);
    }
}

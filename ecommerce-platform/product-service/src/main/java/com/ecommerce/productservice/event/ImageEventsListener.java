package com.ecommerce.productservice.event;

import com.ecommerce.productservice.service.ProductService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

// Consumes media-service's IMAGE_UPLOADED and IMAGE_DELETED { mediaId, productId, userId, url } and keeps
// Product.imageUrls in sync (ADR-006). Avatars (no productId) are ignored.
@Component
public class ImageEventsListener {

    private static final Logger log = LoggerFactory.getLogger(ImageEventsListener.class);

    private final ProductService productService;
    private final ObjectMapper objectMapper;

    public ImageEventsListener(ProductService productService, ObjectMapper objectMapper) {
        this.productService = productService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "${kafka.topics.image-uploaded}")
    public void onImageUploaded(String payload) {
        ProductImage image = parse("IMAGE_UPLOADED", payload);
        if (image != null) {
            productService.linkImage(image.productId(), image.url());
        }
    }

    @KafkaListener(topics = "${kafka.topics.image-deleted}")
    public void onImageDeleted(String payload) {
        ProductImage image = parse("IMAGE_DELETED", payload);
        if (image != null) {
            productService.unlinkImage(image.productId(), image.url());
        }
    }

    // null for an avatar or a malformed message
    private ProductImage parse(String event, String payload) {
        JsonNode node;
        try {
            node = objectMapper.readTree(payload);
        } catch (JsonProcessingException exception) {
            log.error("Ignoring malformed {} message: {}", event, payload);
            return null;
        }
        String productId = text(node, "productId");
        String url = text(node, "url");
        if (productId.isEmpty()) {
            return null; // an avatar: not linked to a product
        }
        if (url.isEmpty()) {
            log.error("Ignoring {} message without url: {}", event, payload);
            return null;
        }
        return new ProductImage(productId, url);
    }

    // The field as text, or "" when it's missing or null
    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? "" : value.asText().trim();
    }

    private record ProductImage(String productId, String url) {
    }
}

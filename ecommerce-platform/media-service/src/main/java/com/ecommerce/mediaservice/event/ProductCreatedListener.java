package com.ecommerce.mediaservice.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

// Consumes PRODUCT_CREATED { productId, userId } from product-service (ADR-006). Nothing in media-service
// depends on it: it only writes an audit log line.
@Component
public class ProductCreatedListener {

    private static final Logger log = LoggerFactory.getLogger(ProductCreatedListener.class);

    @KafkaListener(topics = "${kafka.topics.product-created}")
    public void onProductCreated(String payload) {
        log.info("Audit: PRODUCT_CREATED {}", payload);
    }
}

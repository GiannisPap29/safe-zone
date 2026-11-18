package com.ecommerce.productservice.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class ProductEventPublisherTest {

    private static final String CREATED_TOPIC = "product-created";
    private static final String TOPIC = "product-deleted";

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    private ProductEventPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new ProductEventPublisher(kafkaTemplate, new ObjectMapper(), CREATED_TOPIC, TOPIC);
    }

    @Test
    void publishesProductIdAsKeyAndJsonPayload() {
        when(kafkaTemplate.send(TOPIC, "p1", "{\"productId\":\"p1\"}"))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.publishProductDeleted("p1");

        verify(kafkaTemplate).send(TOPIC, "p1", "{\"productId\":\"p1\"}");
    }

    @Test
    void publishesProductCreatedWithTheSeller() throws Exception {
        when(kafkaTemplate.send(eq(CREATED_TOPIC), eq("p1"), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.publishProductCreated("p1", "s1");

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(kafkaTemplate).send(eq(CREATED_TOPIC), eq("p1"), payload.capture());
        JsonNode event = new ObjectMapper().readTree(payload.getValue());
        assertThat(event.get("productId").asText()).isEqualTo("p1");
        assertThat(event.get("userId").asText()).isEqualTo("s1");
    }

    @Test
    void doesNotThrowWhenKafkaIsUnavailable() {
        // KafkaTemplate.send throws when the broker can't be reached within max.block.ms
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenThrow(new KafkaException("Broker not available"));

        assertThatCode(() -> publisher.publishProductDeleted("p1")).doesNotThrowAnyException();
    }

    @Test
    void doesNotThrowWhenSendingFailsAsynchronously() {
        CompletableFuture<SendResult<String, String>> failed = CompletableFuture
                .failedFuture(new KafkaException("Send failed"));
        when(kafkaTemplate.send(anyString(), anyString(), anyString())).thenReturn(failed);

        assertThatCode(() -> publisher.publishProductDeleted("p1")).doesNotThrowAnyException();
    }
}

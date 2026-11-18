package com.ecommerce.mediaservice.event;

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

import com.ecommerce.mediaservice.model.Media;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class MediaEventPublisherTest {

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    private MediaEventPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new MediaEventPublisher(kafkaTemplate, new ObjectMapper(), "image-uploaded", "image-deleted");
    }

    @Test
    void productImageUploadIsKeyedByProduct() throws Exception {
        when(kafkaTemplate.send(eq("image-uploaded"), eq("p1"), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.publishImageUploaded(media("m1", "p1"));

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(kafkaTemplate).send(eq("image-uploaded"), eq("p1"), payload.capture());
        JsonNode event = new ObjectMapper().readTree(payload.getValue());
        assertThat(event.get("mediaId").asText()).isEqualTo("m1");
        assertThat(event.get("productId").asText()).isEqualTo("p1");
        assertThat(event.get("userId").asText()).isEqualTo("s1");
        assertThat(event.get("url").asText()).isEqualTo("/api/media/images/m1");
    }

    @Test
    void avatarEventIsKeyedByImage() {
        when(kafkaTemplate.send(eq("image-deleted"), eq("m1"), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.publishImageDeleted(media("m1", null));

        verify(kafkaTemplate).send(eq("image-deleted"), eq("m1"), anyString());
    }

    @Test
    void doesNotThrowWhenKafkaIsUnavailable() {
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenThrow(new KafkaException("Broker not available"));

        assertThatCode(() -> publisher.publishImageUploaded(media("m1", "p1"))).doesNotThrowAnyException();
    }

    private static Media media(String id, String productId) {
        Media media = new Media();
        media.setId(id);
        media.setImagePath("images/" + id + ".png");
        media.setProductId(productId);
        media.setUploadedBy("s1");
        return media;
    }
}

package com.ecommerce.mediaservice.event;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ecommerce.mediaservice.service.MediaService;
import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class ProductDeletedListenerTest {

    @Mock
    private MediaService mediaService;

    private ProductDeletedListener listener;

    @BeforeEach
    void setUp() {
        listener = new ProductDeletedListener(mediaService, new ObjectMapper());
    }

    @Test
    void deletesImagesOfTheProductInTheEvent() {
        listener.onProductDeleted("{\"productId\":\"p1\"}");

        verify(mediaService).deleteAllForProduct("p1");
    }

    @ParameterizedTest
    @ValueSource(strings = {"not json", "{}", "{\"productId\":\"\"}", "{\"other\":\"p1\"}"})
    void ignoresMalformedMessages(String payload) {
        listener.onProductDeleted(payload);

        verifyNoInteractions(mediaService);
    }
}

package com.ecommerce.productservice.event;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ecommerce.productservice.service.ProductService;
import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class ImageEventsListenerTest {

    private static final String PRODUCT_IMAGE = "{\"mediaId\":\"m1\",\"productId\":\"p1\",\"userId\":\"s1\",\"url\":\"/api/media/images/m1\"}";

    @Mock
    private ProductService productService;

    private ImageEventsListener listener;

    @BeforeEach
    void setUp() {
        listener = new ImageEventsListener(productService, new ObjectMapper());
    }

    @Test
    void uploadedProductImageIsLinked() {
        listener.onImageUploaded(PRODUCT_IMAGE);

        verify(productService).linkImage("p1", "/api/media/images/m1");
    }

    @Test
    void deletedProductImageIsUnlinked() {
        listener.onImageDeleted(PRODUCT_IMAGE);

        verify(productService).unlinkImage("p1", "/api/media/images/m1");
    }

    @ParameterizedTest
    @ValueSource(strings = {"not json", "{}", "{\"productId\":null,\"url\":\"/api/media/images/m1\"}",
            "{\"productId\":\"p1\"}"})
    void ignoresAvatarsAndMalformedMessages(String payload) {
        listener.onImageUploaded(payload);
        listener.onImageDeleted(payload);

        verifyNoInteractions(productService);
    }
}

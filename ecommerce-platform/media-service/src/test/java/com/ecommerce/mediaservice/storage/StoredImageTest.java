package com.ecommerce.mediaservice.storage;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.ecommerce.mediaservice.storage.ImageStorage.StoredImage;

// A record compares arrays by reference; StoredImage compares the image bytes (safe-zone, SonarQube java:S6218).
class StoredImageTest {

    @Test
    void imagesWithTheSameBytesAndTypeAreEqual() {
        StoredImage first = new StoredImage(new byte[]{1, 2, 3}, "image/png");
        StoredImage second = new StoredImage(new byte[]{1, 2, 3}, "image/png");

        assertThat(first).isEqualTo(second).hasSameHashCodeAs(second);
    }

    @Test
    void differentBytesOrTypeAreNotEqual() {
        StoredImage image = new StoredImage(new byte[]{1, 2, 3}, "image/png");

        assertThat(image).isNotEqualTo(new StoredImage(new byte[]{1, 2, 4}, "image/png"))
                .isNotEqualTo(new StoredImage(new byte[]{1, 2, 3}, "image/jpeg"))
                .isNotEqualTo("not an image");
    }

    @Test
    void toStringShowsTheSizeNotTheBytes() {
        assertThat(new StoredImage(new byte[2048], "image/webp"))
                .hasToString("StoredImage[content=2048 bytes, contentType=image/webp]");
        assertThat(new StoredImage(null, null)).hasToString("StoredImage[content=null, contentType=null]");
    }
}

package com.ecommerce.mediaservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.ecommerce.mediaservice.exception.InvalidImageException;

class ImageValidatorTest {

    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10};
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0};
    static final byte[] GIF = "GIF89a....".getBytes(StandardCharsets.US_ASCII);
    static final byte[] WEBP = "RIFF\0\0\0\0WEBPVP8 ".getBytes(StandardCharsets.US_ASCII);

    private final ImageValidator validator = new ImageValidator();

    @Test
    void acceptsEachAllowedFormat() {
        assertThat(validator.validate(JPEG, "image/jpeg")).isEqualTo("image/jpeg");
        assertThat(validator.validate(PNG, "image/png")).isEqualTo("image/png");
        assertThat(validator.validate(GIF, "image/gif")).isEqualTo("image/gif");
        assertThat(validator.validate(WEBP, "image/webp")).isEqualTo("image/webp");
    }

    @Test
    void acceptsOlderGif87aHeader() {
        assertThat(validator.validate("GIF87a....".getBytes(StandardCharsets.US_ASCII), "image/gif"))
                .isEqualTo("image/gif");
    }

    @Test
    void declaredTypeIsCaseInsensitive() {
        assertThat(validator.validate(PNG, "IMAGE/PNG")).isEqualTo("image/png");
    }

    @Test
    void rejectsEmptyFile() {
        assertThatThrownBy(() -> validator.validate(new byte[0], "image/png"))
                .isInstanceOf(InvalidImageException.class)
                .hasMessage("File is empty");
    }

    @ParameterizedTest
    @ValueSource(strings = {"image/svg+xml", "text/plain", "application/pdf", "image/bmp", ""})
    void rejectsTypesOutsideTheAllowList(String type) {
        assertThatThrownBy(() -> validator.validate(PNG, type))
                .isInstanceOf(InvalidImageException.class)
                .hasMessage("Only JPEG, PNG, GIF and WEBP images are allowed");
    }

    @Test
    void rejectsMissingType() {
        assertThatThrownBy(() -> validator.validate(PNG, null)).isInstanceOf(InvalidImageException.class);
    }

    @Test
    void rejectsTextFileRenamedToPng() {
        byte[] text = "hello, I am not an image".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> validator.validate(text, "image/png"))
                .isInstanceOf(InvalidImageException.class)
                .hasMessage("File content is not a valid PNG image");
    }

    @Test
    void rejectsJpegDeclaredAsPng() {
        assertThatThrownBy(() -> validator.validate(JPEG, "image/png")).isInstanceOf(InvalidImageException.class);
    }

    @Test
    void rejectsRiffFileThatIsNotWebp() {
        byte[] wav = "RIFF\0\0\0\0WAVEfmt ".getBytes(StandardCharsets.US_ASCII);

        assertThatThrownBy(() -> validator.validate(wav, "image/webp")).isInstanceOf(InvalidImageException.class);
    }

    @Test
    void rejectsFileShorterThanTheSignature() {
        assertThatThrownBy(() -> validator.validate(new byte[]{(byte) 0x89, 'P'}, "image/png"))
                .isInstanceOf(InvalidImageException.class);
    }

    @Test
    void mapsTypeToStorageExtension() {
        assertThat(validator.extensionFor("image/jpeg")).isEqualTo("jpg");
        assertThat(validator.extensionFor("image/webp")).isEqualTo("webp");
    }
}

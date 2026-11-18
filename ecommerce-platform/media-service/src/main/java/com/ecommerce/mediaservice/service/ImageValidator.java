package com.ecommerce.mediaservice.service;

import com.ecommerce.mediaservice.exception.InvalidImageException;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;

// Upload checks from ADR-011. The 2 MB limit is enforced earlier, by Spring's multipart settings.
// 1. the file is not empty
// 2. the declared Content-Type is one of JPEG / PNG / GIF / WEBP (no SVG: it can carry scripts)
// 3. the file's first bytes (magic bytes) really are that format, so a renamed file is rejected
@Component
public class ImageValidator {

    // Allowed type -> file extension used in the storage name
    private static final Map<String, String> ALLOWED_TYPES = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/gif", "gif",
            "image/webp", "webp");

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final byte[] GIF87A = "GIF87a".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] GIF89A = "GIF89a".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] RIFF = "RIFF".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] WEBP = "WEBP".getBytes(StandardCharsets.US_ASCII);

    // Returns the validated content type
    public String validate(byte[] content, String declaredType) {
        if (content.length == 0) {
            throw new InvalidImageException("File is empty");
        }

        String type = declaredType == null ? "" : declaredType.toLowerCase();
        if (!ALLOWED_TYPES.containsKey(type)) {
            throw new InvalidImageException("Only JPEG, PNG, GIF and WEBP images are allowed");
        }

        if (!matchesMagicBytes(content, type)) {
            throw new InvalidImageException("File content is not a valid " + ALLOWED_TYPES.get(type).toUpperCase()
                    + " image");
        }
        return type;
    }

    public String extensionFor(String contentType) {
        return ALLOWED_TYPES.get(contentType);
    }

    private boolean matchesMagicBytes(byte[] content, String type) {
        return switch (type) {
            case "image/jpeg" -> startsWith(content, 0, JPEG);
            case "image/png" -> startsWith(content, 0, PNG);
            case "image/gif" -> startsWith(content, 0, GIF87A) || startsWith(content, 0, GIF89A);
            // RIFF....WEBP
            case "image/webp" -> startsWith(content, 0, RIFF) && startsWith(content, 8, WEBP);
            default -> false;
        };
    }

    private boolean startsWith(byte[] content, int offset, byte[] prefix) {
        return content.length >= offset + prefix.length
                && Arrays.equals(content, offset, offset + prefix.length, prefix, 0, prefix.length);
    }
}

package com.ecommerce.mediaservice.exception;

// Also used when the image belongs to another seller's product: the brief asks for 404 when "not owned".
public class MediaNotFoundException extends RuntimeException {
    public MediaNotFoundException() {
        super("Image not found");
    }
}

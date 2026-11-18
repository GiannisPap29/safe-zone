package com.ecommerce.mediaservice.exception;

// 400: empty file, wrong type, or content that doesn't match the declared type (ADR-011).
public class InvalidImageException extends RuntimeException {
    public InvalidImageException(String message) {
        super(message);
    }
}

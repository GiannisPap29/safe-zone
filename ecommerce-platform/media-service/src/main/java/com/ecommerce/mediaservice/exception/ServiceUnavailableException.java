package com.ecommerce.mediaservice.exception;

// 503: a dependency (product-service or the image storage) can't be reached.
public class ServiceUnavailableException extends RuntimeException {
    public ServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}

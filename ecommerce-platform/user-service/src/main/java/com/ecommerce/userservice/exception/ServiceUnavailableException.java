package com.ecommerce.userservice.exception;

public class ServiceUnavailableException extends RuntimeException {
    public ServiceUnavailableException() {
        super("Avatar validation unavailable. Please try again later.");
    }
}

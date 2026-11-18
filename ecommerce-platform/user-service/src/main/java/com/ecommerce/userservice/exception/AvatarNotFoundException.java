package com.ecommerce.userservice.exception;

public class AvatarNotFoundException extends RuntimeException {
    public AvatarNotFoundException() {
        super("Avatar not found or not owned by you");
    }
}

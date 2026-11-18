package com.ecommerce.mediaservice.exception;

// Avatars are replaced (new upload + PUT /api/me), never deleted (docs/DATA-MODEL.md).
public class AvatarDeleteNotAllowedException extends RuntimeException {
    public AvatarDeleteNotAllowedException() {
        super("Avatars can't be deleted; upload a new one to replace it");
    }
}

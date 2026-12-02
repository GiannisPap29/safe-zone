package com.ecommerce.userservice.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// Both fields are optional: only the ones sent (non-null) are changed.
public class UpdateProfileRequest {

    @Size(max = 100)
    // At least one non-blank character. Possessive "*+" doesn't backtrack, so the check is linear in the length.
    @Pattern(regexp = "\\s*+\\S.*", message = "must not be blank")
    private String name;

    // Only image URLs served by Media Service are accepted (see docs/DATA-MODEL.md, avatar flow).
    @Pattern(regexp = "/api/media/images/[A-Za-z0-9-]+", message = "must be a /api/media/images/{id} URL")
    private String avatar;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAvatar() {
        return avatar;
    }

    public void setAvatar(String avatar) {
        this.avatar = avatar;
    }
}

package com.ecommerce.userservice.dto;

import com.ecommerce.userservice.model.Role;

public class LoginResponse {
    private String token;
    private String userId;
    private String email;
    private Role role;

    public LoginResponse(String token, String userId, String email, Role role) {
        this.token = token;
        this.userId = userId;
        this.email = email;
        this.role = role;
    }

    public String getToken() {
        return token;
    }

    public String getUserId() {
        return userId;
    }

    public String getEmail() {
        return email;
    }

    public Role getRole() {
        return role;
    }
}
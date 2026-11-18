package com.ecommerce.userservice.dto;

import com.ecommerce.userservice.model.Role;
import com.ecommerce.userservice.model.User;

public class UserResponse {
    private String id;
    private String name;
    private String email;
    private Role role;
    private String avatar;

    public UserResponse(String id, String name, String email, Role role, String avatar) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.role = role;
        this.avatar = avatar;
    }

    // Never exposes the password
    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.getAvatar());
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public Role getRole() {
        return role;
    }

    public String getAvatar() {
        return avatar;
    }
}

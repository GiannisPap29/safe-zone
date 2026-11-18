package com.ecommerce.userservice.controller;

import com.ecommerce.userservice.dto.UpdateProfileRequest;
import com.ecommerce.userservice.dto.UserResponse;
import com.ecommerce.userservice.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

// The current user is always taken from the token ("sub" = userId), never from the request.
@RestController
@RequestMapping("/api/me")
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public ResponseEntity<UserResponse> getMe(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(UserResponse.from(userService.getProfile(jwt.getSubject())));
    }

    @PutMapping
    public ResponseEntity<UserResponse> updateMe(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateProfileRequest request) {

        return ResponseEntity
                .ok(UserResponse.from(userService.updateProfile(jwt.getSubject(), request, jwt.getTokenValue())));
    }
}

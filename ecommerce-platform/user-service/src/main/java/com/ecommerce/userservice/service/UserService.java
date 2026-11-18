package com.ecommerce.userservice.service;

import com.ecommerce.userservice.dto.UpdateProfileRequest;
import com.ecommerce.userservice.exception.UserNotFoundException;
import com.ecommerce.userservice.model.Role;
import com.ecommerce.userservice.model.User;
import com.ecommerce.userservice.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final MediaClient mediaClient;

    public UserService(UserRepository userRepository, MediaClient mediaClient) {
        this.userRepository = userRepository;
        this.mediaClient = mediaClient;
    }

    public User getProfile(String userId) {
        return userRepository.findById(userId).orElseThrow(UserNotFoundException::new);
    }

    public User updateProfile(String userId, UpdateProfileRequest request, String token) {
        User user = getProfile(userId);

        if (request.getAvatar() != null) {
            // The brief allows avatars for sellers only
            if (user.getRole() != Role.SELLER) {
                throw new AccessDeniedException("Only sellers can set an avatar");
            }
            mediaClient.validateAvatar(request.getAvatar(), token);
        }

        // Validate everything before mutating or saving the profile.
        if (request.getName() != null) {
            user.setName(request.getName().trim());
        }

        if (request.getAvatar() != null) {
            user.setAvatar(request.getAvatar());
        }

        return userRepository.save(user);
    }
}

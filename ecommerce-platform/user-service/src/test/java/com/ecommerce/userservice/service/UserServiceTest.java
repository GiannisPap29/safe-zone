package com.ecommerce.userservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import com.ecommerce.userservice.dto.UpdateProfileRequest;
import com.ecommerce.userservice.exception.UserNotFoundException;
import com.ecommerce.userservice.exception.AvatarNotFoundException;
import com.ecommerce.userservice.exception.ServiceUnavailableException;
import com.ecommerce.userservice.model.Role;
import com.ecommerce.userservice.model.User;
import com.ecommerce.userservice.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final String AVATAR = "/api/media/images/abc123";

    @Mock
    private UserRepository userRepository;

    @Mock
    private MediaClient mediaClient;

    @InjectMocks
    private UserService userService;

    @Test
    void getProfileThrowsWhenUserDoesNotExist() {
        when(userRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getProfile("missing")).isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void updateProfileChangesOnlyTheGivenFields() {
        User user = user(Role.CLIENT, "Old name");
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User updated = userService.updateProfile("u1", request("  New name  ", null), "token");

        assertThat(updated.getName()).isEqualTo("New name");
        assertThat(updated.getAvatar()).isNull();
        verifyNoInteractions(mediaClient);
    }

    @Test
    void sellerCanSetAvatar() {
        User user = user(Role.SELLER, "Seller");
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User updated = userService.updateProfile("u1", request(null, AVATAR), "token");

        assertThat(updated.getAvatar()).isEqualTo(AVATAR);
        assertThat(updated.getName()).isEqualTo("Seller");
        verify(mediaClient).validateAvatar(AVATAR, "token");
    }

    @Test
    void clientCannotSetAvatar() {
        User user = user(Role.CLIENT, "Client");
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.updateProfile("u1", request(null, AVATAR), "token"))
                .isInstanceOf(AccessDeniedException.class);
        verify(userRepository, never()).save(any());
        verifyNoInteractions(mediaClient);
    }

    @Test
    void rejectedAvatarDoesNotChangeAnyProfileFields() {
        User user = user(Role.SELLER, "Original");
        user.setAvatar("/api/media/images/old");
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        doThrow(new AvatarNotFoundException()).when(mediaClient).validateAvatar(AVATAR, "token");

        assertThatThrownBy(() -> userService.updateProfile("u1", request("Changed", AVATAR), "token"))
                .isInstanceOf(AvatarNotFoundException.class);

        assertThat(user.getName()).isEqualTo("Original");
        assertThat(user.getAvatar()).isEqualTo("/api/media/images/old");
        verify(userRepository, never()).save(any());
    }

    @Test
    void unavailableMediaServiceDoesNotSaveProfile() {
        User user = user(Role.SELLER, "Original");
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        doThrow(new ServiceUnavailableException()).when(mediaClient).validateAvatar(AVATAR, "token");

        assertThatThrownBy(() -> userService.updateProfile("u1", request("Changed", AVATAR), "token"))
                .isInstanceOf(ServiceUnavailableException.class);

        assertThat(user.getName()).isEqualTo("Original");
        assertThat(user.getAvatar()).isNull();
        verify(userRepository, never()).save(any());
    }

    private static User user(Role role, String name) {
        User user = new User();
        user.setId("u1");
        user.setName(name);
        user.setRole(role);
        return user;
    }

    private static UpdateProfileRequest request(String name, String avatar) {
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setName(name);
        request.setAvatar(avatar);
        return request;
    }
}

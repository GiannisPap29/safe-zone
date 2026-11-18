package com.ecommerce.userservice.service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.ecommerce.userservice.exception.AvatarNotFoundException;
import com.ecommerce.userservice.exception.ServiceUnavailableException;

@Component
public class MediaClient {

    private static final Pattern AVATAR_URL = Pattern.compile("/api/media/images/([A-Za-z0-9-]+)");
    private final RestClient restClient;

    public MediaClient(@Qualifier("mediaRestClientBuilder") RestClient.Builder builder) {
        this.restClient = builder.baseUrl("http://media-service").build();
    }

    public void validateAvatar(String avatarUrl, String token) {
        Matcher match = AVATAR_URL.matcher(avatarUrl);
        if (!match.matches()) {
            throw new AvatarNotFoundException();
        }

        try {
            ResponseEntity<Void> response = restClient.get()
                    .uri("/api/media/images/{id}/validate-avatar", match.group(1))
                    .headers(headers -> headers.setBearerAuth(token))
                    .retrieve().toBodilessEntity();
            // Only the validation endpoint's explicit success authorizes an association.
            if (response.getStatusCode() != HttpStatus.NO_CONTENT) {
                throw new ServiceUnavailableException();
            }
        } catch (HttpClientErrorException.NotFound exception) {
            throw new AvatarNotFoundException();
        } catch (RestClientException | IllegalStateException exception) {
            // Includes timeouts and missing Eureka instances. Never save an unvalidated URL.
            throw new ServiceUnavailableException();
        }
    }
}

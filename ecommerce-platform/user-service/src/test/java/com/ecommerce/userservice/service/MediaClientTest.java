package com.ecommerce.userservice.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import java.net.SocketTimeoutException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.ecommerce.userservice.exception.AvatarNotFoundException;
import com.ecommerce.userservice.exception.ServiceUnavailableException;

class MediaClientTest {

    private MediaClient client;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new MediaClient(builder);
    }

    @AfterEach
    void verifyRequests() {
        server.verify();
    }

    @Test
    void forwardsTheSellersBearerTokenAndAccepts204() {
        server.expect(requestTo("http://media-service/api/media/images/avatar-1/validate-avatar"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer seller-token"))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        client.validateAvatar("/api/media/images/avatar-1", "seller-token");
    }

    @Test
    void missingOrUnownedAvatarBecomesNotFound() {
        server.expect(requestTo("http://media-service/api/media/images/avatar-1/validate-avatar"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> client.validateAvatar("/api/media/images/avatar-1", "token"))
                .isInstanceOf(AvatarNotFoundException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {200, 202, 401, 403, 500, 503})
    void unexpectedResponsesNeverAuthorizeAnAvatar(int status) {
        server.expect(requestTo("http://media-service/api/media/images/avatar-1/validate-avatar"))
                .andRespond(withStatus(HttpStatusCode.valueOf(status)));

        assertThatThrownBy(() -> client.validateAvatar("/api/media/images/avatar-1", "token"))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void timeoutBecomesServiceUnavailable() {
        server.expect(requestTo("http://media-service/api/media/images/avatar-1/validate-avatar"))
                .andRespond(request -> {
                    throw new SocketTimeoutException("test timeout");
                });

        assertThatThrownBy(() -> client.validateAvatar("/api/media/images/avatar-1", "token"))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void arbitraryUrlsAreRejectedWithoutAnHttpRequest() {
        assertThatThrownBy(() -> client.validateAvatar("https://example.com/image.png", "token"))
                .isInstanceOf(AvatarNotFoundException.class);
    }
}

package com.ecommerce.userservice.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ecommerce.userservice.model.Role;
import com.ecommerce.userservice.model.User;
import com.ecommerce.userservice.repository.UserRepository;
import com.ecommerce.userservice.security.JwtService;
import com.sun.net.httpserver.HttpServer;

// Real User Service -> load balancer -> HTTP test server. Media's JWT/ownership checks are exercised
// separately by MediaApiIntegrationTest; this test verifies the actual cross-service wiring and token relay.
@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "security.jwt.secret=integration-test-secret-with-at-least-32-bytes",
        "spring.cloud.loadbalancer.cache.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.mongo.MongoAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.data.mongo.MongoDataAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.data.mongo.MongoRepositoriesAutoConfiguration"})
@AutoConfigureMockMvc
class AvatarValidationIntegrationTest {

    private static final AtomicInteger RESPONSE = new AtomicInteger(204);
    private static final AtomicReference<String> AUTHORIZATION = new AtomicReference<>();
    private static final AtomicReference<String> PATH = new AtomicReference<>();
    private static final HttpServer MEDIA = startMedia();

    @DynamicPropertySource
    static void mediaProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.discovery.client.simple.instances.media-service[0].uri",
                () -> "http://localhost:" + MEDIA.getAddress().getPort());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private UserRepository userRepository;

    private User user;
    private String token;

    @BeforeEach
    void setUp() {
        RESPONSE.set(204);
        AUTHORIZATION.set(null);
        PATH.set(null);
        user = new User();
        user.setId("seller-1");
        user.setName("Original");
        user.setRole(Role.SELLER);
        when(userRepository.findById("seller-1")).thenReturn(Optional.of(user));
        token = jwtService.generateToken("seller-1", "seller@example.com", "SELLER");
    }

    @AfterAll
    static void stopMedia() {
        MEDIA.stop(0);
    }

    @Test
    void profileUpdateDiscoversMediaAndRelaysTheOriginalJwt() throws Exception {
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(put("/api/me").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"avatar\":\"/api/media/images/avatar-1\"}"))
                .andExpect(status().isOk());

        assertThat(AUTHORIZATION.get()).isEqualTo("Bearer " + token);
        assertThat(PATH.get()).isEqualTo("/api/media/images/avatar-1/validate-avatar");
        assertThat(user.getAvatar()).isEqualTo("/api/media/images/avatar-1");
        verify(userRepository).save(user);
    }

    @Test
    void mediaRejectionOverHttpPreventsSaving() throws Exception {
        RESPONSE.set(404);

        mockMvc.perform(put("/api/me").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Changed\",\"avatar\":\"/api/media/images/avatar-1\"}"))
                .andExpect(status().isNotFound());

        assertThat(user.getName()).isEqualTo("Original");
        assertThat(user.getAvatar()).isNull();
        verify(userRepository, never()).save(any());
    }

    @Test
    void mediaFailureOverHttpPreventsSaving() throws Exception {
        RESPONSE.set(503);

        mockMvc.perform(put("/api/me").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"avatar\":\"/api/media/images/avatar-1\"}"))
                .andExpect(status().isServiceUnavailable());

        assertThat(user.getAvatar()).isNull();
        verify(userRepository, never()).save(any());
    }

    private static HttpServer startMedia() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/api/media/images/", exchange -> {
                AUTHORIZATION.set(exchange.getRequestHeaders().getFirst("Authorization"));
                PATH.set(exchange.getRequestURI().getPath());
                try {
                    exchange.sendResponseHeaders(RESPONSE.get(), -1);
                } finally {
                    exchange.close();
                }
            });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}

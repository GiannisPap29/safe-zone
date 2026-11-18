package com.ecommerce.userservice.integration;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ecommerce.userservice.service.MediaClient;
import com.ecommerce.userservice.exception.AvatarNotFoundException;
import com.ecommerce.userservice.exception.ServiceUnavailableException;

// The whole service (security, validation, MongoDB, error handler) against a real MongoDB in Docker
@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "security.jwt.secret=integration-test-secret-with-at-least-32-bytes"})
@AutoConfigureMockMvc
@Testcontainers
class UserApiIntegrationTest {

    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:8.2");

    @DynamicPropertySource
    static void mongoProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> MONGO.getReplicaSetUrl("users_db"));
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private MediaClient mediaClient;

    @Test
    void registerReturnsUserWithoutPassword() throws Exception {
        String email = uniqueEmail();

        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerJson("Alice", email, "SELLER")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.role").value("SELLER"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void registerWithExistingEmailInOtherCaseReturns409() throws Exception {
        String email = uniqueEmail();
        register(email, "CLIENT");

        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerJson("Bob", email.toUpperCase(), "CLIENT")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void registerWithInvalidFieldsReturns400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"\",\"email\":\"not-an-email\",\"password\":\"123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists())
                .andExpect(jsonPath("$.errors.role").exists());
    }

    @Test
    void registerWithWrongContentTypeReturns400() throws Exception {
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.TEXT_PLAIN).content("hello"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void loginReturnsTokenAndWrongPasswordReturns401() throws Exception {
        String email = uniqueEmail();
        register(email, "CLIENT");

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(loginJson(email, "secret123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("CLIENT"));

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(loginJson(email, "wrong-password")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void meRequiresAValidToken() throws Exception {
        mockMvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Authentication required"));
        mockMvc.perform(get("/api/me").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid or expired token"));
    }

    @Test
    void meReturnsAndUpdatesTheProfileOfTheTokenOwner() throws Exception {
        String email = uniqueEmail();
        register(email, "SELLER");
        String token = login(email);

        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.password").doesNotExist());

        mockMvc.perform(put("/api/me").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"New name\",\"avatar\":\"/api/media/images/abc123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New name"))
                .andExpect(jsonPath("$.avatar").value("/api/media/images/abc123"));

        verify(mediaClient).validateAvatar("/api/media/images/abc123", token);
    }

    @Test
    void clientCannotSetAvatar() throws Exception {
        String email = uniqueEmail();
        register(email, "CLIENT");
        String token = login(email);

        mockMvc.perform(put("/api/me").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"avatar\":\"/api/media/images/abc123\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        verifyNoInteractions(mediaClient);
    }

    @Test
    void rejectedAvatarReturns404AndLeavesTheStoredProfileUnchanged() throws Exception {
        String email = uniqueEmail();
        register(email, "SELLER");
        String token = login(email);
        doThrow(new AvatarNotFoundException()).when(mediaClient).validateAvatar("/api/media/images/missing", token);

        mockMvc.perform(put("/api/me").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Must not be saved\",\"avatar\":\"/api/media/images/missing\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Test user"))
                .andExpect(jsonPath("$.avatar").isEmpty());
    }

    @Test
    void unavailableMediaReturns503AndLeavesTheStoredProfileUnchanged() throws Exception {
        String email = uniqueEmail();
        register(email, "SELLER");
        String token = login(email);
        doThrow(new ServiceUnavailableException()).when(mediaClient).validateAvatar("/api/media/images/abc123", token);

        mockMvc.perform(put("/api/me").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Must not be saved\",\"avatar\":\"/api/media/images/abc123\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));

        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Test user"))
                .andExpect(jsonPath("$.avatar").isEmpty());
    }

    @Test
    void nameOnlyUpdateDoesNotCallMediaService() throws Exception {
        String email = uniqueEmail();
        register(email, "CLIENT");
        String token = login(email);

        mockMvc.perform(put("/api/me").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Updated\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated"));
        verifyNoInteractions(mediaClient);
    }

    @Test
    void avatarMustPointToAnImageOfThisApi() throws Exception {
        String email = uniqueEmail();
        register(email, "SELLER");
        String token = login(email);

        mockMvc.perform(put("/api/me").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"avatar\":\"https://evil.example.com/x.png\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.avatar").exists())
                .andExpect(jsonPath("$.message", not(containsString("evil"))));
    }

    private void register(String email, String role) throws Exception {
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerJson("Test user", email, role)))
                .andExpect(status().isCreated());
    }

    private String login(String email) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(loginJson(email, "secret123")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(body);
        return json.get("token").asText();
    }

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    private static String registerJson(String name, String email, String role) {
        return "{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"password\":\"secret123\",\"role\":\"" + role
                + "\"}";
    }

    private static String loginJson(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }
}

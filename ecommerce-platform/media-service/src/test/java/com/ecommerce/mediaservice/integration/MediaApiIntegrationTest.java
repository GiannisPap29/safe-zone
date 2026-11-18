package com.ecommerce.mediaservice.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.web.client.RestClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import com.ecommerce.mediaservice.service.ProductClient;
import com.ecommerce.mediaservice.model.Media;
import com.ecommerce.mediaservice.repository.MediaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

// The whole service (security, validation, MongoDB, S3 storage, Kafka consumer) against real containers.
// S3Mock stands in for Cloudflare R2 (same S3 API); product-service is replaced by a mock ProductClient.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "eureka.client.enabled=false",
        "security.jwt.secret=" + TestTokens.SECRET,
        "storage.access-key-id=test",
        "storage.secret-access-key=test",
        "storage.region=us-east-1",
        "storage.bucket=" + MediaApiIntegrationTest.BUCKET})
@AutoConfigureMockMvc
@Testcontainers
class MediaApiIntegrationTest {

    static final String BUCKET = "test-bucket";

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 13};

    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:8.2");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.0.0");

    // Started and closed by @Container; the IDE's leak check loses track of it through the builder calls
    @SuppressWarnings("resource")
    @Container
    static final GenericContainer<?> S3 = new GenericContainer<>("adobe/s3mock:4.9.1")
            .withEnv("COM_ADOBE_TESTING_S3MOCK_STORE_INITIAL_BUCKETS", BUCKET)
            .withExposedPorts(9090)
            .waitingFor(Wait.forHttp("/").forPort(9090));

    @DynamicPropertySource
    static void containerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> MONGO.getReplicaSetUrl("media_db"));
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("storage.endpoint", () -> "http://" + S3.getHost() + ":" + S3.getMappedPort(9090));
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ProductClient productClient;

    @Autowired
    private MediaRepository mediaRepository;

    @LocalServerPort
    private int port;

    @Test
    void uploadWithoutTokenReturns401() throws Exception {
        mockMvc.perform(upload(png(), null)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void clientCannotUpload() throws Exception {
        mockMvc.perform(upload(png(), null).header("Authorization", bearer("c1", "CLIENT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void ownerUploadsServesAndListsProductImage() throws Exception {
        String seller = newId();
        String productId = productOwnedBy(seller);

        String id = uploadImage(seller, productId);

        mockMvc.perform(get("/api/media/images/" + id))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(PNG))
                .andExpect(header().string("Cache-Control", "max-age=31536000, public, immutable"))
                .andExpect(header().string("ETag", "\"" + id + "\""));

        mockMvc.perform(get("/api/media/images/" + id).header("If-None-Match", "\"" + id + "\""))
                .andExpect(status().isNotModified());

        mockMvc.perform(get("/api/media/images").param("productId", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].url").value("/api/media/images/" + id));
    }

    @Test
    void uploadToAnotherSellersProductReturns404() throws Exception {
        String productId = productOwnedBy(newId());

        mockMvc.perform(upload(png(), productId).header("Authorization", bearer(newId(), "SELLER")))
                .andExpect(status().isNotFound());
    }

    @Test
    void svgIsRejected() throws Exception {
        MockMultipartFile svg = new MockMultipartFile("file", "x.svg", "image/svg+xml",
                "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>"
                        .getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(upload(svg, null).header("Authorization", bearer(newId(), "SELLER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Only JPEG, PNG, GIF and WEBP images are allowed"));
    }

    @Test
    void textFileRenamedToPngIsRejected() throws Exception {
        MockMultipartFile fake = new MockMultipartFile("file", "photo.png", "image/png",
                "just some text".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(upload(fake, null).header("Authorization", bearer(newId(), "SELLER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("File content is not a valid PNG image"));
    }

    // The 2 MB limit is enforced by Tomcat's multipart parsing, which MockMvc skips: this test uses the real server
    @Test
    void fileOver2MbIsRejected() throws Exception {
        byte[] big = new byte[2 * 1024 * 1024 + 1];
        System.arraycopy(PNG, 0, big, 0, PNG.length);
        MultipartBodyBuilder body = new MultipartBodyBuilder();
        body.part("file", new ByteArrayResource(big) {
            @Override
            public String getFilename() {
                return "big.png";
            }
        }).contentType(MediaType.IMAGE_PNG);

        RestClient client = RestClient.create("http://localhost:" + port);
        String response = client.post().uri("/api/media/images")
                .header("Authorization", bearer(newId(), "SELLER"))
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body.build())
                .exchange((request, reply) -> {
                    assertThat(reply.getStatusCode()).isEqualTo(HttpStatusCode.valueOf(400));
                    return new String(reply.getBody().readAllBytes(), StandardCharsets.UTF_8);
                });
        assertThat(objectMapper.readTree(response).get("message").asText()).isEqualTo("File too large (max 2 MB)");
    }

    @Test
    void missingFileIsRejected() throws Exception {
        mockMvc.perform(multipart("/api/media/images").param("productId", "p1")
                .header("Authorization", bearer(newId(), "SELLER")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void onlyTheOwnerCanDeleteAnImage() throws Exception {
        String seller = newId();
        String productId = productOwnedBy(seller);
        String id = uploadImage(seller, productId);

        mockMvc.perform(delete("/api/media/images/" + id).header("Authorization", bearer(newId(), "SELLER")))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/media/images/" + id).header("Authorization", bearer(seller, "SELLER")))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/media/images/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void avatarCannotBeDeleted() throws Exception {
        String seller = newId();
        String id = uploadImage(seller, null);

        mockMvc.perform(delete("/api/media/images/" + id).header("Authorization", bearer(seller, "SELLER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/media/images/" + id)).andExpect(status().isOk());
    }

    @Test
    void avatarValidationRequiresASellerToken() throws Exception {
        mockMvc.perform(get("/api/media/images/any/validate-avatar"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/media/images/any/validate-avatar")
                .header("Authorization", bearer("client", "CLIENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownAvatarIsValidButAnotherSellersAvatarIsNot() throws Exception {
        String seller = newId();
        String id = uploadImage(seller, null);
        assertThat(mediaRepository.findById(id).orElseThrow().getUploadedBy()).isEqualTo(seller);

        mockMvc.perform(get("/api/media/images/" + id + "/validate-avatar")
                .header("Authorization", bearer(seller, "SELLER")))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/media/images/" + id + "/validate-avatar")
                .header("Authorization", bearer(newId(), "SELLER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void productImageCannotBeValidatedAsAnAvatar() throws Exception {
        String seller = newId();
        String id = uploadImage(seller, productOwnedBy(seller));

        mockMvc.perform(get("/api/media/images/" + id + "/validate-avatar")
                .header("Authorization", bearer(seller, "SELLER")))
                .andExpect(status().isNotFound());
    }

    @Test
    void missingAndLegacyAvatarsCannotBeValidated() throws Exception {
        String seller = newId();
        mockMvc.perform(get("/api/media/images/" + newId() + "/validate-avatar")
                .header("Authorization", bearer(seller, "SELLER")))
                .andExpect(status().isNotFound());

        Media legacy = new Media();
        legacy.setImagePath("legacy.png");
        mediaRepository.save(legacy);
        mockMvc.perform(get("/api/media/images/" + legacy.getId() + "/validate-avatar")
                .header("Authorization", bearer(seller, "SELLER")))
                .andExpect(status().isNotFound());
    }

    @Test
    void productDeletedEventRemovesThatProductsImages() throws Exception {
        String seller = newId();
        String productId = productOwnedBy(seller);
        String first = uploadImage(seller, productId);
        String second = uploadImage(seller, productId);

        try (KafkaProducer<String, String> producer = new KafkaProducer<>(
                Map.of(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers()),
                new StringSerializer(), new StringSerializer())) {
            producer.send(new ProducerRecord<>("product-deleted", productId,
                    "{\"productId\":\"" + productId + "\"}")).get();
        }

        long deadline = System.currentTimeMillis() + 20_000;
        int remaining;
        do {
            Thread.sleep(500);
            String body = mockMvc.perform(get("/api/media/images").param("productId", productId))
                    .andReturn().getResponse().getContentAsString();
            remaining = objectMapper.readTree(body).size();
        } while (remaining > 0 && System.currentTimeMillis() < deadline);

        assertThat(remaining).isZero();
        mockMvc.perform(get("/api/media/images/" + first)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/media/images/" + second)).andExpect(status().isNotFound());
    }

    @Test
    void uploadAndDeletePublishImageEventsKeyedByProduct() throws Exception {
        String seller = newId();
        String productId = productOwnedBy(seller);

        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest"),
                new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of("image-uploaded", "image-deleted"));

            String id = uploadImage(seller, productId);
            mockMvc.perform(delete("/api/media/images/" + id).header("Authorization", bearer(seller, "SELLER")))
                    .andExpect(status().isNoContent());

            Map<String, JsonNode> events = new HashMap<>();
            long deadline = System.currentTimeMillis() + 15_000;
            while (events.size() < 2 && System.currentTimeMillis() < deadline) {
                for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(500))) {
                    if (productId.equals(record.key())) {
                        events.put(record.topic(), objectMapper.readTree(record.value()));
                    }
                }
            }

            assertThat(events).containsOnlyKeys("image-uploaded", "image-deleted");
            for (JsonNode event : events.values()) {
                assertThat(event.get("mediaId").asText()).isEqualTo(id);
                assertThat(event.get("productId").asText()).isEqualTo(productId);
                assertThat(event.get("url").asText()).isEqualTo("/api/media/images/" + id);
            }
        }
    }

    private String productOwnedBy(String seller) {
        String productId = newId();
        when(productClient.findOwnerId(productId)).thenReturn(Optional.of(seller));
        return productId;
    }

    private String uploadImage(String seller, String productId) throws Exception {
        String body = mockMvc.perform(upload(png(), productId).header("Authorization", bearer(seller, "SELLER")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asText();
    }

    private static MockMultipartHttpServletRequestBuilder upload(MockMultipartFile file, String productId) {
        MockMultipartHttpServletRequestBuilder request = multipart("/api/media/images").file(file);
        if (productId != null) {
            request.param("productId", productId);
        }
        return request;
    }

    private static MockMultipartFile png() {
        return new MockMultipartFile("file", "image.png", "image/png", PNG);
    }

    private static String bearer(String userId, String role) {
        return "Bearer " + TestTokens.token(userId, role);
    }

    private static String newId() {
        return UUID.randomUUID().toString();
    }
}

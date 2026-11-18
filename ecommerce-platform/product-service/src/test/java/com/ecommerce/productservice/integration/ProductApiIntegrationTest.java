package com.ecommerce.productservice.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import com.fasterxml.jackson.databind.ObjectMapper;

// The whole service (security, validation, MongoDB, Kafka producer) against real containers in Docker
@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "security.jwt.secret=" + TestTokens.SECRET})
@AutoConfigureMockMvc
@Testcontainers
class ProductApiIntegrationTest {

    private static final String CREATED_TOPIC = "product-created";
    private static final String TOPIC = "product-deleted";

    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:8.2");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.0.0");

    @DynamicPropertySource
    static void containerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> MONGO.getReplicaSetUrl("products_db"));
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void readsArePublic() throws Exception {
        mockMvc.perform(get("/api/products")).andExpect(status().isOk());
    }

    @Test
    void unknownProductReturns404Json() throws Exception {
        mockMvc.perform(get("/api/products/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void createWithoutTokenReturns401Json() throws Exception {
        mockMvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(productJson("Lamp")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void createWithExpiredTokenReturns401() throws Exception {
        mockMvc.perform(post("/api/products").header("Authorization", bearer(TestTokens.expiredToken("s1", "SELLER")))
                .contentType(MediaType.APPLICATION_JSON).content(productJson("Lamp")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void clientCannotCreateProducts() throws Exception {
        mockMvc.perform(post("/api/products").header("Authorization", bearer(TestTokens.token("c1", "CLIENT")))
                .contentType(MediaType.APPLICATION_JSON).content(productJson("Lamp")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void sellerCreatesProductOwnedByTokenSubject() throws Exception {
        String seller = newId();

        mockMvc.perform(post("/api/products").header("Authorization", bearer(TestTokens.token(seller, "SELLER")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Lamp\",\"price\":19.99,\"quantity\":3,\"userId\":\"someone-else\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.userId").value(seller))
                .andExpect(jsonPath("$.price").value(19.99));
    }

    @Test
    void invalidProductReturns400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/products").header("Authorization", bearer(TestTokens.token("s1", "SELLER")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\" \",\"price\":0,\"quantity\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.price").exists())
                .andExpect(jsonPath("$.errors.quantity").exists());
    }

    @Test
    void userIdFilterReturnsOnlyThatSellersProducts() throws Exception {
        String seller = newId();
        create(seller, "First");
        create(seller, "Second");
        create(newId(), "Other seller's");

        mockMvc.perform(get("/api/products").param("userId", seller))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].userId", everyItem(is(seller))));
    }

    @Test
    void onlyTheOwnerCanUpdate() throws Exception {
        String owner = newId();
        String id = create(owner, "Lamp");

        mockMvc.perform(put("/api/products/" + id).header("Authorization", bearer(TestTokens.token(newId(), "SELLER")))
                .contentType(MediaType.APPLICATION_JSON).content(productJson("Hacked")))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/products/" + id).header("Authorization", bearer(TestTokens.token(owner, "SELLER")))
                .contentType(MediaType.APPLICATION_JSON).content(productJson("Renamed")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Renamed"));
    }

    @Test
    void createPublishesProductCreatedEventWithTheSeller() throws Exception {
        String owner = newId();

        try (KafkaConsumer<String, String> consumer = consumer()) {
            consumer.subscribe(List.of(CREATED_TOPIC));

            String id = create(owner, "Lamp");

            ConsumerRecord<String, String> event = pollFor(consumer, id);
            assertThat(objectMapper.readTree(event.value()).get("productId").asText()).isEqualTo(id);
            assertThat(objectMapper.readTree(event.value()).get("userId").asText()).isEqualTo(owner);
        }
    }

    @Test
    void imageEventsKeepImageUrlsInSyncAndAnUpdateKeepsThem() throws Exception {
        String owner = newId();
        String id = create(owner, "Lamp");

        try (KafkaProducer<String, String> producer = new KafkaProducer<>(
                Map.of(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers()),
                new StringSerializer(), new StringSerializer())) {
            producer.send(new ProducerRecord<>("image-uploaded", id, imageEvent(id, "m1"))).get();
            producer.send(new ProducerRecord<>("image-uploaded", id, imageEvent(id, "m2"))).get();
            awaitImageUrls(id, List.of("/api/media/images/m1", "/api/media/images/m2"));

            // Editing the product doesn't touch its images
            mockMvc.perform(put("/api/products/" + id).header("Authorization",
                    bearer(TestTokens.token(owner, "SELLER")))
                    .contentType(MediaType.APPLICATION_JSON).content(productJson("Renamed")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.imageUrls.length()").value(2));

            producer.send(new ProducerRecord<>("image-deleted", id, imageEvent(id, "m1"))).get();
            awaitImageUrls(id, List.of("/api/media/images/m2"));
        }
    }

    private static String imageEvent(String productId, String mediaId) {
        return "{\"mediaId\":\"" + mediaId + "\",\"productId\":\"" + productId
                + "\",\"userId\":\"s1\",\"url\":\"/api/media/images/" + mediaId + "\"}";
    }

    // Events are consumed asynchronously: wait up to 20 s for GET /api/products/{id} to show these URLs
    private void awaitImageUrls(String productId, List<String> expected) throws Exception {
        long deadline = System.currentTimeMillis() + 20_000;
        List<String> urls;
        do {
            Thread.sleep(300);
            String body = mockMvc.perform(get("/api/products/" + productId))
                    .andReturn().getResponse().getContentAsString();
            List<String> current = new ArrayList<>();
            objectMapper.readTree(body).get("imageUrls").forEach(url -> current.add(url.asText()));
            urls = current;
        } while (!urls.equals(expected) && System.currentTimeMillis() < deadline);
        assertThat(urls).isEqualTo(expected);
    }

    @Test
    void ownerDeletesProductAndProductDeletedEventIsPublished() throws Exception {
        String owner = newId();
        String id = create(owner, "Lamp");

        try (KafkaConsumer<String, String> consumer = consumer()) {
            consumer.subscribe(List.of(TOPIC));

            mockMvc.perform(delete("/api/products/" + id).header("Authorization",
                    bearer(TestTokens.token(newId(), "SELLER"))))
                    .andExpect(status().isNotFound());
            mockMvc.perform(delete("/api/products/" + id).header("Authorization",
                    bearer(TestTokens.token(owner, "SELLER"))))
                    .andExpect(status().isNoContent());
            mockMvc.perform(get("/api/products/" + id)).andExpect(status().isNotFound());

            ConsumerRecord<String, String> event = pollFor(consumer, id);
            assertThat(event.key()).isEqualTo(id);
            assertThat(objectMapper.readTree(event.value()).get("productId").asText()).isEqualTo(id);
        }
    }

    private String create(String seller, String name) throws Exception {
        String body = mockMvc.perform(post("/api/products")
                .header("Authorization", bearer(TestTokens.token(seller, "SELLER")))
                .contentType(MediaType.APPLICATION_JSON).content(productJson(name)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asText();
    }

    private static KafkaConsumer<String, String> consumer() {
        return new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest"),
                new StringDeserializer(), new StringDeserializer());
    }

    // Waits up to 15 s for the event about this product (other tests may publish events too)
    private static ConsumerRecord<String, String> pollFor(KafkaConsumer<String, String> consumer, String productId) {
        List<String> seen = new ArrayList<>();
        long deadline = System.currentTimeMillis() + 15_000;
        while (System.currentTimeMillis() < deadline) {
            for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(500))) {
                if (productId.equals(record.key())) {
                    return record;
                }
                seen.add(record.key());
            }
        }
        throw new AssertionError("No PRODUCT_DELETED event for " + productId + "; saw " + seen);
    }

    private static String productJson(String name) {
        return "{\"name\":\"" + name + "\",\"description\":\"A product\",\"price\":10.5,\"quantity\":2}";
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static String newId() {
        return UUID.randomUUID().toString();
    }
}

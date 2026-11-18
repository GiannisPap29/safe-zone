package com.ecommerce.mediaservice.service;

import com.ecommerce.mediaservice.exception.ServiceUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Optional;

// Asks product-service (found through Eureka) who owns a product: REST for ownership checks (ADR-006).
@Component
public class ProductClient {

    private final RestClient restClient;

    public ProductClient(RestClient.Builder loadBalancedBuilder) {
        this.restClient = loadBalancedBuilder.baseUrl("http://product-service").build();
    }

    // The owner's userId, or empty if the product doesn't exist
    public Optional<String> findOwnerId(String productId) {
        try {
            ProductOwner product = restClient.get()
                    .uri("/api/products/{id}", productId)
                    .retrieve()
                    .body(ProductOwner.class);
            return Optional.ofNullable(product).map(ProductOwner::userId);
        } catch (HttpClientErrorException exception) {
            if (exception.getStatusCode() == HttpStatus.NOT_FOUND) {
                return Optional.empty();
            }
            throw new ServiceUnavailableException("Product service error", exception);
        } catch (RestClientException | IllegalStateException exception) {
            // IllegalStateException: no product-service instance registered in Eureka
            throw new ServiceUnavailableException("Product service unavailable", exception);
        }
    }

    // Only the field we need from product-service's ProductResponse
    private record ProductOwner(String userId) {
    }
}

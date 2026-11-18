package com.ecommerce.productservice.service;

import com.ecommerce.productservice.dto.ProductRequest;
import com.ecommerce.productservice.event.ProductEventPublisher;
import com.ecommerce.productservice.exception.ProductNotFoundException;
import com.ecommerce.productservice.model.Product;
import com.ecommerce.productservice.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);

    private final ProductRepository productRepository;
    private final ProductEventPublisher eventPublisher;

    public ProductService(ProductRepository productRepository, ProductEventPublisher eventPublisher) {
        this.productRepository = productRepository;
        this.eventPublisher = eventPublisher;
    }

    // All products, or only one seller's products when userId is given (seller dashboard)
    public List<Product> list(String userId) {
        return userId == null ? productRepository.findAll() : productRepository.findByUserId(userId);
    }

    public Product get(String id) {
        return productRepository.findById(id).orElseThrow(ProductNotFoundException::new);
    }

    public Product create(String userId, ProductRequest request) {
        Product product = new Product();
        apply(product, request);
        product.setUserId(userId);
        Product saved = productRepository.save(product);
        eventPublisher.publishProductCreated(saved.getId(), userId);
        return saved;
    }

    public Product update(String id, String userId, ProductRequest request) {
        Product product = getOwned(id, userId);
        apply(product, request);
        // Only the edited fields are written, so image URLs linked meanwhile by Kafka events are kept
        return productRepository.updateDetails(product).orElseThrow(ProductNotFoundException::new);
    }

    // IMAGE_UPLOADED (Kafka): link the image to its product. Adding the same URL twice changes nothing.
    public void linkImage(String productId, String url) {
        if (!productRepository.addImageUrl(productId, url)) {
            log.warn("Image {} uploaded for unknown product {}", url, productId);
        }
    }

    // IMAGE_DELETED (Kafka): unlink it
    public void unlinkImage(String productId, String url) {
        productRepository.removeImageUrl(productId, url);
    }

    public void delete(String id, String userId) {
        Product product = getOwned(id, userId);
        productRepository.delete(product);
        eventPublisher.publishProductDeleted(product.getId());
    }

    // Another seller's product is reported as missing (404), so its existence isn't revealed.
    private Product getOwned(String id, String userId) {
        Product product = get(id);
        if (!product.getUserId().equals(userId)) {
            throw new ProductNotFoundException();
        }
        return product;
    }

    private void apply(Product product, ProductRequest request) {
        product.setName(request.getName().trim());
        product.setDescription(request.getDescription() == null ? null : request.getDescription().trim());
        product.setPrice(request.getPrice());
        product.setQuantity(request.getQuantity());
    }
}

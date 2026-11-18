package com.ecommerce.mediaservice.service;

import com.ecommerce.mediaservice.event.MediaEventPublisher;
import com.ecommerce.mediaservice.exception.AvatarDeleteNotAllowedException;
import com.ecommerce.mediaservice.exception.MediaNotFoundException;
import com.ecommerce.mediaservice.exception.ProductNotFoundException;
import com.ecommerce.mediaservice.model.Media;
import com.ecommerce.mediaservice.repository.MediaRepository;
import com.ecommerce.mediaservice.storage.ImageStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

@Service
public class MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);

    private final MediaRepository mediaRepository;
    private final ImageStorage imageStorage;
    private final ImageValidator imageValidator;
    private final ProductClient productClient;
    private final MediaEventPublisher eventPublisher;

    public MediaService(MediaRepository mediaRepository, ImageStorage imageStorage, ImageValidator imageValidator,
            ProductClient productClient, MediaEventPublisher eventPublisher) {
        this.mediaRepository = mediaRepository;
        this.imageStorage = imageStorage;
        this.imageValidator = imageValidator;
        this.productClient = productClient;
        this.eventPublisher = eventPublisher;
    }

    // productId given -> product image (the seller must own the product); no productId -> avatar
    public Media upload(String userId, String productId, byte[] content, String declaredType) {
        String contentType = imageValidator.validate(content, declaredType);

        String normalizedProductId = productId == null || productId.isBlank() ? null : productId.trim();
        if (normalizedProductId != null) {
            checkOwnsProduct(normalizedProductId, userId, ProductNotFoundException::new);
        }

        // Random storage name: never the client's file name (ADR-011)
        String key = "images/" + UUID.randomUUID() + "." + imageValidator.extensionFor(contentType);
        imageStorage.put(key, content, contentType);

        Media media = new Media();
        media.setImagePath(key);
        media.setProductId(normalizedProductId);
        media.setUploadedBy(userId);
        Media saved;
        try {
            saved = mediaRepository.save(media);
        } catch (RuntimeException exception) {
            // don't leave an orphan file if the record can't be saved
            imageStorage.delete(key);
            throw exception;
        }
        // IMAGE_UPLOADED: product-service adds the URL to Product.imageUrls
        eventPublisher.publishImageUploaded(saved);
        return saved;
    }

    public Media get(String id) {
        return mediaRepository.findById(id).orElseThrow(MediaNotFoundException::new);
    }

    public void validateAvatarOwnership(String id, String userId) {
        Media media = get(id);

        if (media.getProductId() != null
                || media.getUploadedBy() == null
                || !media.getUploadedBy().equals(userId)) {
            throw new MediaNotFoundException();
        }
    }

    public ImageStorage.StoredImage getContent(Media media) {
        return imageStorage.get(media.getImagePath());
    }

    public List<Media> listByProduct(String productId) {
        return mediaRepository.findByProductId(productId);
    }

    public void delete(String id, String userId) {
        Media media = get(id);
        if (media.getProductId() == null) {
            throw new AvatarDeleteNotAllowedException();
        }
        // Another seller's image (or one whose product is gone) is reported as missing
        checkOwnsProduct(media.getProductId(), userId, MediaNotFoundException::new);

        imageStorage.delete(media.getImagePath());
        mediaRepository.delete(media);
        // IMAGE_DELETED: product-service removes the URL from Product.imageUrls
        eventPublisher.publishImageDeleted(media);
    }

    // PRODUCT_DELETED (Kafka): remove all images of that product. The product is gone, so no IMAGE_DELETED events.
    public void deleteAllForProduct(String productId) {
        List<Media> images = mediaRepository.findByProductId(productId);
        for (Media media : images) {
            imageStorage.delete(media.getImagePath());
            mediaRepository.delete(media);
        }
        log.info("Deleted {} image(s) of deleted product {}", images.size(), productId);
    }

    private void checkOwnsProduct(String productId, String userId, Supplier<? extends RuntimeException> notFound) {
        String ownerId = productClient.findOwnerId(productId).orElseThrow(notFound);
        if (!ownerId.equals(userId)) {
            throw notFound.get();
        }
    }
}

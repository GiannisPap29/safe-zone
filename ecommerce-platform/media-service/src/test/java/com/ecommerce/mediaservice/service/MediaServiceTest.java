package com.ecommerce.mediaservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ecommerce.mediaservice.event.MediaEventPublisher;
import com.ecommerce.mediaservice.exception.AvatarDeleteNotAllowedException;
import com.ecommerce.mediaservice.exception.InvalidImageException;
import com.ecommerce.mediaservice.exception.MediaNotFoundException;
import com.ecommerce.mediaservice.exception.ProductNotFoundException;
import com.ecommerce.mediaservice.model.Media;
import com.ecommerce.mediaservice.repository.MediaRepository;
import com.ecommerce.mediaservice.storage.ImageStorage;

@ExtendWith(MockitoExtension.class)
class MediaServiceTest {

    private static final byte[] PNG = ImageValidatorTest.PNG;

    @Mock
    private MediaRepository mediaRepository;

    @Mock
    private ImageStorage imageStorage;

    @Mock
    private ProductClient productClient;

    @Mock
    private MediaEventPublisher eventPublisher;

    private MediaService mediaService;

    @BeforeEach
    void setUp() {
        // The real validator: these tests also cover how upload uses it
        mediaService = new MediaService(mediaRepository, imageStorage, new ImageValidator(), productClient,
                eventPublisher);
    }

    @Test
    void ownerUploadsProductImageUnderRandomName() {
        when(productClient.findOwnerId("p1")).thenReturn(Optional.of("seller-1"));
        when(mediaRepository.save(any(Media.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Media media = mediaService.upload("seller-1", " p1 ", PNG, "image/png");

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(imageStorage).put(key.capture(), eq(PNG), eq("image/png"));
        assertThat(key.getValue()).matches("images/[0-9a-f-]{36}\\.png");
        assertThat(media.getImagePath()).isEqualTo(key.getValue());
        assertThat(media.getProductId()).isEqualTo("p1");
        assertThat(media.getUploadedBy()).isEqualTo("seller-1");
        verify(eventPublisher).publishImageUploaded(media);
    }

    @Test
    void uploadWithoutProductIdIsAnAvatar() {
        when(mediaRepository.save(any(Media.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Media media = mediaService.upload("seller-1", "  ", PNG, "image/png");

        assertThat(media.getProductId()).isNull();
        assertThat(media.getUploadedBy()).isEqualTo("seller-1");
        verifyNoInteractions(productClient);
    }

    @Test
    void uploadToAnotherSellersProductIsReportedAsNotFound() {
        when(productClient.findOwnerId("p1")).thenReturn(Optional.of("seller-1"));

        assertThatThrownBy(() -> mediaService.upload("seller-2", "p1", PNG, "image/png"))
                .isInstanceOf(ProductNotFoundException.class);
        verifyNoInteractions(imageStorage);
    }

    @Test
    void uploadToMissingProductIsReportedAsNotFound() {
        when(productClient.findOwnerId("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> mediaService.upload("seller-1", "missing", PNG, "image/png"))
                .isInstanceOf(ProductNotFoundException.class);
    }

    @Test
    void invalidFileIsRejectedBeforeAnythingIsStored() {
        assertThatThrownBy(() -> mediaService.upload("seller-1", "p1", "not an image".getBytes(), "image/png"))
                .isInstanceOf(InvalidImageException.class);
        verifyNoInteractions(imageStorage, productClient, mediaRepository);
    }

    @Test
    void storedFileIsRemovedWhenTheRecordCannotBeSaved() {
        when(mediaRepository.save(any(Media.class))).thenThrow(new RuntimeException("database down"));

        assertThatThrownBy(() -> mediaService.upload("seller-1", null, PNG, "image/png"))
                .isInstanceOf(RuntimeException.class);

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(imageStorage).put(key.capture(), any(), any());
        verify(imageStorage).delete(key.getValue());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void ownerDeletesProductImage() {
        Media media = media("m1", "images/a.png", "p1");
        when(mediaRepository.findById("m1")).thenReturn(Optional.of(media));
        when(productClient.findOwnerId("p1")).thenReturn(Optional.of("seller-1"));

        mediaService.delete("m1", "seller-1");

        verify(imageStorage).delete("images/a.png");
        verify(mediaRepository).delete(media);
        verify(eventPublisher).publishImageDeleted(media);
    }

    @Test
    void deletingAnotherSellersImageIsReportedAsNotFound() {
        when(mediaRepository.findById("m1")).thenReturn(Optional.of(media("m1", "images/a.png", "p1")));
        when(productClient.findOwnerId("p1")).thenReturn(Optional.of("seller-1"));

        assertThatThrownBy(() -> mediaService.delete("m1", "seller-2")).isInstanceOf(MediaNotFoundException.class);
        verifyNoInteractions(imageStorage);
        verify(mediaRepository, never()).delete(any());
    }

    @Test
    void avatarCannotBeDeleted() {
        when(mediaRepository.findById("m1")).thenReturn(Optional.of(media("m1", "images/a.png", null)));

        assertThatThrownBy(() -> mediaService.delete("m1", "seller-1"))
                .isInstanceOf(AvatarDeleteNotAllowedException.class);
        verifyNoInteractions(imageStorage, productClient);
    }

    @Test
    void deletingMissingImageThrowsNotFound() {
        when(mediaRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> mediaService.delete("missing", "seller-1"))
                .isInstanceOf(MediaNotFoundException.class);
    }

    @Test
    void deletedProductLosesAllItsImages() {
        Media first = media("m1", "images/a.png", "p1");
        Media second = media("m2", "images/b.jpg", "p1");
        when(mediaRepository.findByProductId("p1")).thenReturn(List.of(first, second));

        mediaService.deleteAllForProduct("p1");

        verify(imageStorage).delete("images/a.png");
        verify(imageStorage).delete("images/b.jpg");
        verify(mediaRepository).delete(first);
        verify(mediaRepository).delete(second);
    }

    @Test
    void deletedProductWithoutImagesDoesNothing() {
        when(mediaRepository.findByProductId("p1")).thenReturn(List.of());

        mediaService.deleteAllForProduct("p1");

        verify(imageStorage, never()).delete(anyString());
    }

    @Test
    void ownAvatarIsAcceptedWithoutReadingStorage() {
        Media avatar = media("m1", "images/a.png", null);
        avatar.setUploadedBy("seller-1");
        when(mediaRepository.findById("m1")).thenReturn(Optional.of(avatar));

        mediaService.validateAvatarOwnership("m1", "seller-1");

        verifyNoInteractions(imageStorage, productClient);
    }

    @Test
    void anotherSellersAvatarIsRejected() {
        Media avatar = media("m1", "images/a.png", null);
        avatar.setUploadedBy("seller-1");
        when(mediaRepository.findById("m1")).thenReturn(Optional.of(avatar));

        assertThatThrownBy(() -> mediaService.validateAvatarOwnership("m1", "seller-2"))
                .isInstanceOf(MediaNotFoundException.class);
    }

    @Test
    void productImageCannotBeUsedAsAvatarEvenByItsUploader() {
        Media image = media("m1", "images/a.png", "p1");
        image.setUploadedBy("seller-1");
        when(mediaRepository.findById("m1")).thenReturn(Optional.of(image));

        assertThatThrownBy(() -> mediaService.validateAvatarOwnership("m1", "seller-1"))
                .isInstanceOf(MediaNotFoundException.class);
    }

    @Test
    void legacyAvatarWithoutUploaderIsRejected() {
        when(mediaRepository.findById("m1")).thenReturn(Optional.of(media("m1", "images/a.png", null)));

        assertThatThrownBy(() -> mediaService.validateAvatarOwnership("m1", "seller-1"))
                .isInstanceOf(MediaNotFoundException.class);
    }

    @Test
    void missingAvatarIsRejected() {
        when(mediaRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> mediaService.validateAvatarOwnership("missing", "seller-1"))
                .isInstanceOf(MediaNotFoundException.class);
    }

    private static Media media(String id, String imagePath, String productId) {
        Media media = new Media();
        media.setId(id);
        media.setImagePath(imagePath);
        media.setProductId(productId);
        return media;
    }
}

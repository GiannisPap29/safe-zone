package com.ecommerce.mediaservice.controller;

import com.ecommerce.mediaservice.dto.MediaResponse;
import com.ecommerce.mediaservice.model.Media;
import com.ecommerce.mediaservice.service.MediaService;
import com.ecommerce.mediaservice.storage.ImageStorage;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

// Image reads are public; upload, delete and avatar validation need a SELLER token (SecurityConfig).
@RestController
@RequestMapping("/api/media/images")
public class MediaController {
    private final MediaService mediaService;

    public MediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    // multipart/form-data: "file" (required) and "productId" (optional; without it the image is an avatar)
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MediaResponse> upload(@AuthenticationPrincipal Jwt jwt,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "productId", required = false) String productId) throws IOException {

        Media media = mediaService.upload(jwt.getSubject(), productId, file.getBytes(), file.getContentType());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(MediaResponse.from(media));
    }

    // The images of one product
    @GetMapping
    public ResponseEntity<List<MediaResponse>> listByProduct(@RequestParam String productId) {
        return ResponseEntity.ok(mediaService.listByProduct(productId).stream().map(MediaResponse::from).toList());
    }

    // An image never changes once uploaded (a new upload gets a new id), so browsers may cache it for a year.
    // The ETag lets a browser revalidate cheaply (304 Not Modified).
    @GetMapping("/{id}")
    public ResponseEntity<byte[]> serve(@PathVariable String id,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch) {

        Media media = mediaService.get(id);
        String etag = "\"" + media.getId() + "\"";
        CacheControl cacheControl = CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();

        if (etag.equals(ifNoneMatch)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).cacheControl(cacheControl).build();
        }

        ImageStorage.StoredImage image = mediaService.getContent(media);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.contentType()))
                .eTag(etag)
                .cacheControl(cacheControl)
                .body(image.content());
    }

    @GetMapping("/{id}/validate-avatar")
    public ResponseEntity<Void> validateAvatar(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        mediaService.validateAvatarOwnership(id, jwt.getSubject());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        mediaService.delete(id, jwt.getSubject());
        return ResponseEntity.noContent().build();
    }
}

package com.ecommerce.mediaservice.dto;

import com.ecommerce.mediaservice.model.Media;

// The storage key (imagePath) stays internal; clients get the URL that serves the image.
public class MediaResponse {
    private String id;
    private String url;
    private String productId;

    public MediaResponse(String id, String url, String productId) {
        this.id = id;
        this.url = url;
        this.productId = productId;
    }

    public static MediaResponse from(Media media) {
        return new MediaResponse(media.getId(), "/api/media/images/" + media.getId(), media.getProductId());
    }

    public String getId() {
        return id;
    }

    public String getUrl() {
        return url;
    }

    public String getProductId() {
        return productId;
    }
}

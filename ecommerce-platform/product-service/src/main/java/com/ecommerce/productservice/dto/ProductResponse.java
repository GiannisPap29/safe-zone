package com.ecommerce.productservice.dto;

import com.ecommerce.productservice.model.Product;

import java.util.List;

public class ProductResponse {
    private String id;
    private String name;
    private String description;
    private Double price;
    private Integer quantity;
    private String userId;
    private List<String> imageUrls;

    public ProductResponse(String id, String name, String description, Double price, Integer quantity,
            String userId, List<String> imageUrls) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.price = price;
        this.quantity = quantity;
        this.userId = userId;
        this.imageUrls = imageUrls;
    }

    public static ProductResponse from(Product product) {
        return new ProductResponse(product.getId(), product.getName(), product.getDescription(),
                product.getPrice(), product.getQuantity(), product.getUserId(),
                product.getImageUrls() == null ? List.of() : product.getImageUrls());
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Double getPrice() {
        return price;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public String getUserId() {
        return userId;
    }

    public List<String> getImageUrls() {
        return imageUrls;
    }
}

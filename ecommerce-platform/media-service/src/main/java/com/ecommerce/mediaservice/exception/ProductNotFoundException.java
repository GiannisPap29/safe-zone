package com.ecommerce.mediaservice.exception;

// Upload for a product that doesn't exist, or that belongs to another seller.
public class ProductNotFoundException extends RuntimeException {
    public ProductNotFoundException() {
        super("Product not found");
    }
}

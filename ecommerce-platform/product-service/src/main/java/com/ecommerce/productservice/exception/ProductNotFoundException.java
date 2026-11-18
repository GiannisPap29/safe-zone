package com.ecommerce.productservice.exception;

// Also used when the product belongs to another seller: the brief asks for 404 when "not owned".
public class ProductNotFoundException extends RuntimeException {
    public ProductNotFoundException() {
        super("Product not found");
    }
}

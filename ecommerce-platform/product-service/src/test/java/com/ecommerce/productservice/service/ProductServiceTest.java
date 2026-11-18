package com.ecommerce.productservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ecommerce.productservice.dto.ProductRequest;
import com.ecommerce.productservice.event.ProductEventPublisher;
import com.ecommerce.productservice.exception.ProductNotFoundException;
import com.ecommerce.productservice.model.Product;
import com.ecommerce.productservice.repository.ProductRepository;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private ProductEventPublisher eventPublisher;

    @InjectMocks
    private ProductService productService;

    @Test
    void listWithoutUserIdReturnsAllProducts() {
        List<Product> all = List.of(product("p1", "seller-1"), product("p2", "seller-2"));
        when(productRepository.findAll()).thenReturn(all);

        assertThat(productService.list(null)).isEqualTo(all);
    }

    @Test
    void listWithUserIdReturnsOnlyThatSellersProducts() {
        List<Product> own = List.of(product("p1", "seller-1"));
        when(productRepository.findByUserId("seller-1")).thenReturn(own);

        assertThat(productService.list("seller-1")).isEqualTo(own);
        verify(productRepository, never()).findAll();
    }

    @Test
    void getThrowsWhenProductDoesNotExist() {
        when(productRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.get("missing")).isInstanceOf(ProductNotFoundException.class);
    }

    @Test
    void createSetsOwnerFromTokenAndTrimsText() {
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Product created = productService.create("seller-1", request("  Lamp  ", "  Bright  ", 19.99, 3));

        assertThat(created.getUserId()).isEqualTo("seller-1");
        assertThat(created.getName()).isEqualTo("Lamp");
        assertThat(created.getDescription()).isEqualTo("Bright");
        assertThat(created.getPrice()).isEqualTo(19.99);
        assertThat(created.getQuantity()).isEqualTo(3);
        assertThat(created.getImageUrls()).isEmpty();
        verify(eventPublisher).publishProductCreated(created.getId(), "seller-1");
    }

    @Test
    void createAllowsMissingDescription() {
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Product created = productService.create("seller-1", request("Lamp", null, 5.0, 0));

        assertThat(created.getDescription()).isNull();
    }

    @Test
    void ownerCanUpdateProductButNotItsOwner() {
        Product existing = product("p1", "seller-1");
        when(productRepository.findById("p1")).thenReturn(Optional.of(existing));
        when(productRepository.updateDetails(any(Product.class)))
                .thenAnswer(invocation -> Optional.of(invocation.getArgument(0)));

        Product updated = productService.update("p1", "seller-1", request("New name", null, 10.0, 1));

        assertThat(updated.getName()).isEqualTo("New name");
        assertThat(updated.getUserId()).isEqualTo("seller-1");
    }

    @Test
    void updatingAnotherSellersProductIsReportedAsNotFound() {
        when(productRepository.findById("p1")).thenReturn(Optional.of(product("p1", "seller-1")));

        assertThatThrownBy(() -> productService.update("p1", "seller-2", request("Hacked", null, 1.0, 1)))
                .isInstanceOf(ProductNotFoundException.class);
        verify(productRepository, never()).updateDetails(any());
    }

    @Test
    void productDeletedWhileBeingEditedIsReportedAsNotFound() {
        when(productRepository.findById("p1")).thenReturn(Optional.of(product("p1", "seller-1")));
        when(productRepository.updateDetails(any(Product.class))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.update("p1", "seller-1", request("Lamp", null, 1.0, 1)))
                .isInstanceOf(ProductNotFoundException.class);
    }

    @Test
    void uploadedImageIsLinkedAndDeletedImageUnlinked() {
        when(productRepository.addImageUrl("p1", "/api/media/images/m1")).thenReturn(true);

        productService.linkImage("p1", "/api/media/images/m1");
        productService.unlinkImage("p1", "/api/media/images/m1");

        verify(productRepository).addImageUrl("p1", "/api/media/images/m1");
        verify(productRepository).removeImageUrl("p1", "/api/media/images/m1");
    }

    @Test
    void ownerDeletesProductAndEventIsPublished() {
        Product existing = product("p1", "seller-1");
        when(productRepository.findById("p1")).thenReturn(Optional.of(existing));

        productService.delete("p1", "seller-1");

        verify(productRepository).delete(existing);
        verify(eventPublisher).publishProductDeleted("p1");
    }

    @Test
    void deletingAnotherSellersProductIsReportedAsNotFoundAndPublishesNothing() {
        when(productRepository.findById("p1")).thenReturn(Optional.of(product("p1", "seller-1")));

        assertThatThrownBy(() -> productService.delete("p1", "seller-2"))
                .isInstanceOf(ProductNotFoundException.class);
        verify(productRepository, never()).delete(any());
        verify(eventPublisher, never()).publishProductDeleted(anyString());
    }

    private static Product product(String id, String userId) {
        Product product = new Product();
        product.setId(id);
        product.setName("Old name");
        product.setPrice(1.0);
        product.setQuantity(1);
        product.setUserId(userId);
        return product;
    }

    private static ProductRequest request(String name, String description, Double price, Integer quantity) {
        ProductRequest request = new ProductRequest();
        request.setName(name);
        request.setDescription(description);
        request.setPrice(price);
        request.setQuantity(quantity);
        return request;
    }
}

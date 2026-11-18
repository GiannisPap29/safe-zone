package com.ecommerce.productservice.repository;

import com.ecommerce.productservice.model.Product;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import java.util.Optional;

// Picked up by Spring Data as the implementation of ProductRepositoryCustom (the "Impl" suffix)
public class ProductRepositoryImpl implements ProductRepositoryCustom {

    private final MongoTemplate mongoTemplate;

    public ProductRepositoryImpl(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public Optional<Product> updateDetails(Product product) {
        Update update = new Update()
                .set("name", product.getName())
                .set("description", product.getDescription())
                .set("price", product.getPrice())
                .set("quantity", product.getQuantity());
        return Optional.ofNullable(mongoTemplate.findAndModify(byId(product.getId()), update,
                FindAndModifyOptions.options().returnNew(true), Product.class));
    }

    @Override
    public boolean addImageUrl(String productId, String url) {
        return mongoTemplate.updateFirst(byId(productId), new Update().addToSet("imageUrls", url), Product.class)
                .getMatchedCount() > 0;
    }

    @Override
    public boolean removeImageUrl(String productId, String url) {
        return mongoTemplate.updateFirst(byId(productId), new Update().pull("imageUrls", url), Product.class)
                .getMatchedCount() > 0;
    }

    private static Query byId(String id) {
        return Query.query(Criteria.where("_id").is(id));
    }
}

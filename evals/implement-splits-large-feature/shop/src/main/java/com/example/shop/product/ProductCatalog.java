package com.example.shop.product;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** The products of the shop. They are fixed for now. */
@Component
public class ProductCatalog {

    private final List<Product> products = List.of(
            new Product("lamp", "Desk lamp", new BigDecimal("39.90")),
            new Product("chair", "Office chair", new BigDecimal("189.00")),
            new Product("mug", "Coffee mug", new BigDecimal("8.50")));

    public List<Product> all() {
        return products;
    }

    public Optional<Product> find(String id) {
        return products.stream().filter(product -> product.id().equals(id)).findFirst();
    }
}

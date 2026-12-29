package com.example.shop.product;

import java.math.BigDecimal;

/** A product that the shop sells. */
public record Product(String id, String name, BigDecimal price) {}

package com.example.inventorySync;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record StockUpdate(
        String sku,
        String name,
        String brand,
        String category,
        String description,
        long priceCents,
        int stock
) {}

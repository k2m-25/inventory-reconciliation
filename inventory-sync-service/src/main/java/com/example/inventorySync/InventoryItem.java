package com.example.inventorySync;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.Data;

import java.time.Instant;

@Data
@Entity
@Table(name = "inventory_items")
@JsonIgnoreProperties(ignoreUnknown = true)
public class InventoryItem {

    @Id
    @Column(nullable = false, unique = true, length = 64)
    private String sku;

    @Column(nullable = false)
    private String name;

    @Column(length = 64)
    private String brand;

    @Column(length = 64)
    private String category;

    @Column(length = 512)
    private String description;

    @Column(name = "price_cents", nullable = false)
    private long priceCents;

    @Column(nullable = false)
    private int stock;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public InventoryItem() {
    }

    public InventoryItem(String sku, String name, String brand, String category,
                         String description, long priceCents, int stock) {
        this.sku = sku;
        this.name = name;
        this.brand = brand;
        this.category = category;
        this.description = description;
        this.priceCents = priceCents;
        this.stock = stock;
        this.active = true;
        this.updatedAt = Instant.now();
    }
}


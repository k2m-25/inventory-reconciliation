package com.example.inventorySync;

public class InventoryConstant {
    public static final String UPSERT_SQL = """
            INSERT INTO inventory_items (sku, name, brand, category, description, price_cents, stock, active, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, true, NOW())
            ON CONFLICT (sku) DO UPDATE SET
                name = EXCLUDED.name,
                brand = EXCLUDED.brand,
                category = EXCLUDED.category,
                description = EXCLUDED.description,
                price_cents = EXCLUDED.price_cents,
                stock = EXCLUDED.stock,
                active = true,
                updated_at = NOW()
            WHERE inventory_items.name IS DISTINCT FROM EXCLUDED.name
               OR inventory_items.brand IS DISTINCT FROM EXCLUDED.brand
               OR inventory_items.category IS DISTINCT FROM EXCLUDED.category
               OR inventory_items.description IS DISTINCT FROM EXCLUDED.description
               OR inventory_items.price_cents IS DISTINCT FROM EXCLUDED.price_cents
               OR inventory_items.stock IS DISTINCT FROM EXCLUDED.stock
               OR inventory_items.active = false
            """;
}

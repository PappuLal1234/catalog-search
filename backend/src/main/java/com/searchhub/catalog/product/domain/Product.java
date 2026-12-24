package com.searchhub.catalog.product.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Persistence model for the {@code products} collection. Never returned from the API directly:
 * {@code nameKey} and {@code active} are internal fields.
 */
@Document(collection = Product.COLLECTION)
public class Product {

    public static final String COLLECTION = "products";

    @Id
    private String id;
    private String name;
    /** Lower-cased (Locale.ROOT) copy of {@code name}, used for literal prefix matching. */
    private String nameKey;
    private Category category;
    private int priceCents;
    private boolean active;

    protected Product() {
        // for Spring Data
    }

    public Product(String id, String name, String nameKey, Category category, int priceCents, boolean active) {
        this.id = id;
        this.name = name;
        this.nameKey = nameKey;
        this.category = category;
        this.priceCents = priceCents;
        this.active = active;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getNameKey() { return nameKey; }
    public Category getCategory() { return category; }
    public int getPriceCents() { return priceCents; }
    public boolean isActive() { return active; }
}

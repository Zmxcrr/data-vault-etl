package com.datavault.etl.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public class Product {
    private final String name;
    private final BigDecimal catalogPrice;
    private final UUID rowguid;
    private final Instant modifiedDate;

    public Product(String name, BigDecimal catalogPrice,
                   UUID rowguid, Instant modifiedDate) {
        this.name = name;
        this.catalogPrice = catalogPrice;
        this.rowguid = rowguid;
        this.modifiedDate = modifiedDate;
    }

    public String getName() { return name; }
    public BigDecimal getCatalogPrice() { return catalogPrice; }
    public UUID getRowguid() { return rowguid; }
    public Instant getModifiedDate() { return modifiedDate; }
}
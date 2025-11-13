package com.datavault.etl.model;

import java.math.BigDecimal;
import java.util.UUID;

public class DealItem {
    private final UUID dealGuid;
    private final UUID productGuid;
    private final int quantity;
    private final BigDecimal unitPrice;

    public DealItem(UUID dealGuid, UUID productGuid,
                    int quantity, BigDecimal unitPrice) {
        this.dealGuid = dealGuid;
        this.productGuid = productGuid;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
    }

    public UUID getDealGuid() { return dealGuid; }
    public UUID getProductGuid() { return productGuid; }
    public int getQuantity() { return quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
}
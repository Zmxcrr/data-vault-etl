package com.datavault.etl.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class Deal {
    private final UUID customerGuid;
    private final UUID dealGuid;
    private final Instant dealDate;
    private final BigDecimal totalAmount;
    private final Instant modifiedDate;
    private final List<DealItem> items;

    public Deal(UUID customerGuid, UUID dealGuid,
                Instant dealDate, BigDecimal totalAmount, Instant modifiedDate) {
        this.customerGuid = customerGuid;
        this.dealGuid = dealGuid;
        this.dealDate = dealDate;
        this.totalAmount = totalAmount;
        this.modifiedDate = modifiedDate;
        this.items = new ArrayList<>();
    }

    public void addItem(DealItem item) {
        items.add(item);
    }

    public UUID getCustomerGuid() { return customerGuid; }
    public UUID getDealGuid() { return dealGuid; }
    public Instant getDealDate() { return dealDate; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public Instant getModifiedDate() { return modifiedDate; }
    public List<DealItem> getItems() { return items; }
}
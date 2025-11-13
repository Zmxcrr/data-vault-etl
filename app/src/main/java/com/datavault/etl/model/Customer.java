package com.datavault.etl.model;

import java.time.Instant;
import java.util.UUID;

public class Customer {
    private final String name;
    private final UUID rowguid;
    private final Instant modifiedDate;

    public Customer(String name, UUID rowguid, Instant modifiedDate) {
        this.name = name;
        this.rowguid = rowguid;
        this.modifiedDate = modifiedDate;
    }

    public String getName() { return name; }
    public UUID getRowguid() { return rowguid; }
    public Instant getModifiedDate() { return modifiedDate; }
}
package com.flashsale.inventory;

import jakarta.persistence.*;

@Entity
@Table(name = "inventory")
public class Inventory {
    @Id
    private Long productId;
    private int available;
    private int reserved;

    protected Inventory() {
    }

    public Long getProductId() { return productId; }
    public int getAvailable() { return available; }
    public int getReserved() { return reserved; }
}

package com.flashsale.inventory;

public record InventoryResponse(Long productId, int available, int reserved) {

    static InventoryResponse from(Inventory i) {
        return new InventoryResponse(i.getProductId(), i.getAvailable(), i.getReserved());
    }
}

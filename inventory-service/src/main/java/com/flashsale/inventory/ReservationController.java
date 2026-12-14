package com.flashsale.inventory;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/reservations")
public class ReservationController {
    private final InventoryService service;

    public ReservationController(InventoryService service) {
        this.service = service;
    }

    @DeleteMapping("/{orderId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(@PathVariable("orderId") Long orderId) {
        service.cancelReservation(orderId);
    }
}

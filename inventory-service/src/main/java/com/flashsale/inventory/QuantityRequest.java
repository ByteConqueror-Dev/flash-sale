package com.flashsale.inventory;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** orderId is optional; when present, repeating the same reservation has no further effect. */
public record QuantityRequest(@NotNull @Positive @Max(5) Integer quantity, @Positive Long orderId) {
}

package com.flashsale.product;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

public record CreateProductRequest(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 1000) String description,
        @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal price,
        @NotNull Instant saleStartsAt,
        @NotNull Instant saleEndsAt) {

    @AssertTrue(message = "saleEndsAt must be after saleStartsAt")
    public boolean isSaleWindowValid() {
        return saleStartsAt == null || saleEndsAt == null || saleEndsAt.isAfter(saleStartsAt);
    }
}

package com.agriconnect.marketplace.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class MarketPriceRequest {
    @NotBlank
    private String cropName;

    @NotBlank
    private String marketName;

    @NotBlank
    private String county;

    @NotNull
    @DecimalMin(value = "0.01", message = "Price must be greater than zero")
    private BigDecimal price;

    @NotBlank
    private String unit;

    @NotNull
    @PastOrPresent(message = "Observation date cannot be in the future")
    private LocalDate observedAt;
}

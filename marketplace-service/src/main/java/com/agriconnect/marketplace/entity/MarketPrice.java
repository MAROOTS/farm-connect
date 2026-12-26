package com.agriconnect.marketplace.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "market_prices", indexes = {
        @Index(name = "idx_market_prices_crop_place_date", columnList = "crop_name,market_name,county,observed_at")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MarketPrice {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "crop_name", nullable = false, length = 100)
    private String cropName;

    @Column(name = "market_name", nullable = false, length = 120)
    private String marketName;

    @Column(nullable = false, length = 100)
    private String county;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(nullable = false, length = 24)
    private String unit;

    @Column(name = "observed_at", nullable = false)
    private LocalDate observedAt;

    @Column(nullable = false, length = 80)
    private String submittedBy;

    @CreationTimestamp
    private LocalDateTime createdAt;
}

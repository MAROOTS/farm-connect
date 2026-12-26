package com.agriconnect.marketplace.repository;

import com.agriconnect.marketplace.entity.MarketPrice;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface MarketPriceRepository extends JpaRepository<MarketPrice, UUID> {
    @Query("select p from MarketPrice p where " +
            "(:crop is null or lower(p.cropName) = lower(:crop)) and " +
            "(:location is null or lower(p.marketName) = lower(:location) or lower(p.county) = lower(:location)) and " +
            "p.observedAt >= :fromDate order by p.observedAt desc, p.createdAt desc")
    List<MarketPrice> searchRecent(@Param("crop") String crop,
                                   @Param("location") String location,
                                   @Param("fromDate") LocalDate fromDate,
                                   Pageable pageable);
}

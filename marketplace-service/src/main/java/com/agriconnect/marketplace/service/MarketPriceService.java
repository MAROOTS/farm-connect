package com.agriconnect.marketplace.service;

import com.agriconnect.marketplace.dto.MarketPriceRequest;
import com.agriconnect.marketplace.entity.MarketPrice;
import com.agriconnect.marketplace.repository.MarketPriceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MarketPriceService {
    private final MarketPriceRepository repository;

    public MarketPrice record(MarketPriceRequest request, String userId) {
        MarketPrice price = MarketPrice.builder()
                .cropName(request.getCropName().trim())
                .marketName(request.getMarketName().trim())
                .county(request.getCounty().trim())
                .price(request.getPrice())
                .unit(request.getUnit().trim())
                .observedAt(request.getObservedAt())
                .submittedBy(userId)
                .build();
        return repository.save(price);
    }

    public List<MarketPrice> search(String crop, String location, int days) {
        int safeDays = Math.clamp(days, 1, 365);
        return repository.searchRecent(clean(crop), clean(location),
                LocalDate.now().minusDays(safeDays - 1L), PageRequest.of(0, 200));
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

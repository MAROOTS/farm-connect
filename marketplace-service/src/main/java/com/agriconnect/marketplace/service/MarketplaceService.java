package com.agriconnect.marketplace.service;

import com.agriconnect.marketplace.dto.*;
import com.agriconnect.marketplace.entity.*;
import com.agriconnect.marketplace.event.OrderEvent;
import com.agriconnect.marketplace.event.OrderEventPublisher;
import com.agriconnect.marketplace.repository.*;
import com.agriconnect.common.exception.AgriConnectException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class MarketplaceService {

    private final ListingRepository listingRepository;
    private final OrderRepository orderRepository;
    private final OrderEventPublisher orderEventPublisher;
    private final MpesaService mpesaService;



    public Listing createListing(ListingRequest request,
                                 String farmerId, String farmerEmail) {
        Listing listing = Listing.builder()
                .title(request.getTitle())
                .description(request.getDescription())
                .farmerLocation(request.getFarmerLocation())
                .pricePerUnit(request.getPricePerUnit())
                .unit(request.getUnit())
                .quantityAvailable(request.getQuantityAvailable())
                .category(request.getCategory())
                .imageUrls(request.getImageUrls() != null
                        ? request.getImageUrls()
                        : new ArrayList<>())
                .farmerId(farmerId)
                .farmerName(farmerEmail)
                .farmerEmail(farmerEmail)
                .status(ListingStatus.ACTIVE)
                .build();

        return listingRepository.save(listing);
    }

    public List<Listing> getActiveListings() {
        return listingRepository.findByStatus(ListingStatus.ACTIVE);
    }

    public List<Listing> getListingsByCategory(String category) {
        return listingRepository.findByCategoryAndStatus(
                category, ListingStatus.ACTIVE);
    }

    public List<Listing> getMyListings(String farmerId) {
        return listingRepository.findByFarmerIdAndStatus(
                farmerId, ListingStatus.ACTIVE);
    }



    @Transactional
    public Order placeOrder(OrderRequest request, String buyerId, String buyerEmail) {
        Listing listing = listingRepository.findById(request.getListingId())
                .orElseThrow(() -> new AgriConnectException(
                        "Listing not found", HttpStatus.NOT_FOUND));

        if (listing.getStatus() != ListingStatus.ACTIVE) {
            throw new AgriConnectException(
                    "Listing is no longer available", HttpStatus.BAD_REQUEST);
        }

        if (listing.getQuantityAvailable() < request.getQuantity()) {
            throw new AgriConnectException(
                    "Insufficient quantity available", HttpStatus.BAD_REQUEST);
        }

        BigDecimal total = listing.getPricePerUnit()
                .multiply(BigDecimal.valueOf(request.getQuantity()));

        Order order = Order.builder()
                .listingId(listing.getId())
                .buyerId(buyerId)
                .buyerPhone(request.getBuyerPhone())
                .buyerEmail(buyerEmail)
                .quantity(request.getQuantity())
                .totalAmount(total)
                .status(OrderStatus.PENDING_PAYMENT)
                .build();

        order = orderRepository.save(order);

        // Initiate M-Pesa STK Push instead of SMS OTP
        try {
            var paymentResponse = mpesaService.initiateSTKPush(
                    request.getBuyerPhone(),
                    total.doubleValue(),
                    order.getId().toString()
            );
            Object checkoutId = paymentResponse == null ? null : paymentResponse.get("CheckoutRequestID");
            if (checkoutId instanceof String id && !id.isBlank()) {
                order.setMpesaCheckoutRequestId(id);
                order = orderRepository.save(order);
            }
            log.info("M-Pesa STK Push initiated for order {}",
                    order.getId());
        } catch (Exception e) {
            log.error("M-Pesa STK Push failed: {}", e.getMessage());
            order.setStatus(OrderStatus.FAILED);
            order = orderRepository.save(order);
        }

        // Publish only after M-Pesa accepted the request and returned a checkout ID.
        if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
            orderEventPublisher.publish(OrderEvent.builder()
                    .orderId(order.getId().toString())
                    .listingId(listing.getId().toString())
                    .buyerId(buyerId)
                    .buyerPhone(request.getBuyerPhone())
                    .buyerEmail(buyerEmail)
                    .listingTitle(listing.getTitle())
                    .farmerName(listing.getFarmerName())
                    .farmerEmail(listing.getFarmerName())
                    .quantity(request.getQuantity())
                    .totalAmount(total)
                    .status("ORDER_PLACED")
                    .timestamp(LocalDateTime.now())
                    .build());
        }

        return order;
    }

    public List<Order> getMyOrders(String buyerId) {
        return orderRepository.findByBuyerId(buyerId);
    }
}

package com.elyashevich.rental_ms;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rentals")
class RentalController {

    private final RentalService service;

    RentalController(RentalService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<RentalResponse> create(@AuthenticationPrincipal UUID actor, @RequestBody @Valid CreateRental body) {
        Rental rental = service.create(actor, body.propertyId(), body.startDate(), body.endDate());
        return ResponseEntity.created(URI.create("/api/rentals/" + rental.id())).body(RentalResponse.from(rental));
    }

    @GetMapping
    List<RentalResponse> list(
        @AuthenticationPrincipal UUID actor,
        @RequestParam(defaultValue = "0") @Min(0) int page,
        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        return service.list(actor, page, size).stream().map(RentalResponse::from).toList();
    }

    @GetMapping("/{id}")
    RentalResponse get(@AuthenticationPrincipal UUID actor, @PathVariable UUID id) {
        return RentalResponse.from(service.get(actor, id));
    }

    @PostMapping("/{id}/cancel")
    RentalResponse cancel(@AuthenticationPrincipal UUID actor, @PathVariable UUID id) {
        return RentalResponse.from(service.cancel(actor, id));
    }

    @PostMapping("/{id}/payment")
    ResponseEntity<RentalResponse> pay(@AuthenticationPrincipal UUID actor, @PathVariable UUID id) {
        return ResponseEntity.accepted().body(RentalResponse.from(service.requestPayment(actor, id)));
    }

    record CreateRental(@NotNull UUID propertyId, @NotNull LocalDate startDate, @NotNull LocalDate endDate) {
    }

    record RentalResponse(
        UUID id,
        UUID propertyId,
        UUID ownerId,
        UUID tenantId,
        LocalDate startDate,
        LocalDate endDate,
        long dailyPriceCents,
        long totalCents,
        Rental.Status status,
        UUID paymentId,
        PaymentStatus paymentStatus,
        Instant createdAt
    ) {
        static RentalResponse from(Rental rental) {
            PaymentStatus paymentStatus = switch (rental.status()) {
                case PAYMENT_PENDING -> PaymentStatus.PENDING;
                case PAID -> PaymentStatus.PAID;
                case RESERVED, CANCELLED -> rental.paymentId() == null
                    ? PaymentStatus.NOT_REQUESTED : PaymentStatus.FAILED;
            };
            return new RentalResponse(rental.id(), rental.propertyId(), rental.ownerId(), rental.tenantId(),
                rental.startDate(), rental.endDate(), rental.dailyPriceCents(), rental.totalCents(),
                rental.status(), rental.paymentId(), paymentStatus, rental.createdAt());
        }
    }

    enum PaymentStatus {
        NOT_REQUESTED,
        PENDING,
        FAILED,
        PAID
    }
}

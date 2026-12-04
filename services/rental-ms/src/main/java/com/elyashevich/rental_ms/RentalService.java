package com.elyashevich.rental_ms;

import com.elyashevich.internal.InternalClients;
import com.elyashevich.internal.grpc.PropertyReply;
import com.elyashevich.utills.lock.DistributedLock;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class RentalService {

    private static final String EXCLUSION_VIOLATION = "23P01";
    private static final long MAX_DAYS = 365;

    private final RentalRepository repository;
    private final InternalClients clients;
    private final Clock clock;

    RentalService(RentalRepository repository, InternalClients clients, Clock clock) {
        this.repository = repository;
        this.clients = clients;
        this.clock = clock;
    }

    @DistributedLock(key = "#property")
    Rental create(UUID tenant, UUID property, LocalDate start, LocalDate end) {
        long days = ChronoUnit.DAYS.between(start, end);
        if (start.isBefore(LocalDate.now(clock)) || days < 1 || days > MAX_DAYS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "The start date must be current or future and the duration must be from 1 to 365 days");
        }

        checkTenant(tenant);
        PropertyReply listing = findProperty(property);
        UUID owner = UUID.fromString(listing.getOwnerId());
        if (owner.equals(tenant)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Owners cannot rent their own property");
        }

        long dailyPrice = listing.getDailyPriceCents();
        long total = Math.multiplyExact(dailyPrice, days);
        try {
            return repository.create(property, owner, tenant, start, end, dailyPrice, total);
        } catch (DataIntegrityViolationException exception) {
            if (exception.getMostSpecificCause() instanceof SQLException sql
                && EXCLUSION_VIOLATION.equals(sql.getSQLState())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Property is already reserved for these dates");
            }
            throw exception;
        }
    }

    List<Rental> list(UUID actor, int page, int size) {
        return repository.list(actor, (long) page * size, size);
    }

    Rental get(UUID actor, UUID rentalId) {
        return findRental(actor, rentalId, false);
    }

    @Transactional
    Rental cancel(UUID actor, UUID rentalId) {
        Rental rental = findRental(actor, rentalId, true);
        return switch (rental.status()) {
            case RESERVED -> repository.cancel(rentalId);
            case CANCELLED -> rental;
            case PAYMENT_PENDING, PAID -> throw new ResponseStatusException(HttpStatus.CONFLICT,
                "A rental with a pending or completed payment cannot be cancelled");
        };
    }

    @Transactional
    Rental requestPayment(UUID actor, UUID rentalId) {
        Rental rental = findRental(actor, rentalId, true);
        if (!actor.equals(rental.tenantId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the tenant may request payment");
        }
        return switch (rental.status()) {
            case RESERVED -> {
                if (rental.startDate().isBefore(LocalDate.now(clock))) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "The rental has already started");
                }
                yield repository.queuePayment(rentalId, UUID.randomUUID());
            }
            case PAYMENT_PENDING, PAID -> rental;
            case CANCELLED -> throw new ResponseStatusException(HttpStatus.CONFLICT, "The rental is cancelled");
        };
    }

    private Rental findRental(UUID actor, UUID rentalId, boolean lock) {
        return repository.find(rentalId, actor, lock)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rental not found"));
    }

    private void checkTenant(UUID tenant) {
        try {
            clients.getUser(tenant);
        } catch (StatusRuntimeException exception) {
            if (exception.getStatus().getCode() == Status.Code.NOT_FOUND) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User no longer exists");
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "User service unavailable", exception);
        }
    }

    private PropertyReply findProperty(UUID property) {
        try {
            return clients.getProperty(property);
        } catch (StatusRuntimeException exception) {
            if (exception.getStatus().getCode() == Status.Code.NOT_FOUND) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Property not found");
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Property service unavailable", exception);
        }
    }
}

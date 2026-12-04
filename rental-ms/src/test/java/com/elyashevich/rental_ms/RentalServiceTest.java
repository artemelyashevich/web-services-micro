package com.elyashevich.rental_ms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.elyashevich.internal.InternalClients;
import com.elyashevich.internal.grpc.PropertyReply;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.server.ResponseStatusException;

class RentalServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-03T00:00:00Z");
    private static final LocalDate START = LocalDate.of(2026, 12, 4);
    private static final LocalDate END = START.plusDays(2);
    private static final UUID PROPERTY = UUID.randomUUID();
    private static final UUID OWNER = UUID.randomUUID();
    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID ID = UUID.randomUUID();

    private RentalRepository repository;
    private InternalClients clients;
    private RentalService service;

    @BeforeEach
    void setUp() {
        repository = mock(RentalRepository.class);
        clients = mock(InternalClients.class);
        service = new RentalService(repository, clients, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void chargesOnlyTheNightsBeforeTheEndDateAtTheCatalogPrice() {
        mockListing();
        Rental expected = rental(Rental.Status.RESERVED, null);
        when(repository.create(PROPERTY, OWNER, TENANT, START, END, 5000, 10000)).thenReturn(expected);

        assertThat(service.create(TENANT, PROPERTY, START, END)).isEqualTo(expected);

        verify(clients).getUser(TENANT);
    }

    @Test
    void rejectsEmptyDateRangeBeforeCallingOtherServices() {
        assertThatThrownBy(() -> service.create(TENANT, PROPERTY, START, START))
            .isInstanceOf(ResponseStatusException.class)
            .hasMessageContaining("400 BAD_REQUEST");

        verifyNoInteractions(clients, repository);
    }

    @Test
    void translatesThePostgresExclusionViolationToAConflict() {
        mockListing();
        when(repository.create(PROPERTY, OWNER, TENANT, START, END, 5000, 10000))
            .thenThrow(new DataIntegrityViolationException("overlap", new SQLException("overlap", "23P01")));

        assertThatThrownBy(() -> service.create(TENANT, PROPERTY, START, END))
            .isInstanceOf(ResponseStatusException.class)
            .hasMessageContaining("409 CONFLICT");
    }

    @Test
    void pendingPaymentPreventsCancellationAndRepeatedRequestsReuseIt() {
        Rental pending = rental(Rental.Status.PAYMENT_PENDING, UUID.randomUUID());
        when(repository.find(ID, TENANT, true)).thenReturn(Optional.of(pending));

        assertThat(service.requestPayment(TENANT, ID)).isEqualTo(pending);
        assertThatThrownBy(() -> service.cancel(TENANT, ID))
            .isInstanceOf(ResponseStatusException.class)
            .hasMessageContaining("409 CONFLICT");
    }

    @Test
    void tenantCanRetryADeclinedPaymentWithANewIdentifier() {
        UUID failedPayment = UUID.randomUUID();
        when(repository.find(ID, TENANT, true))
            .thenReturn(Optional.of(rental(Rental.Status.RESERVED, failedPayment)));
        when(repository.queuePayment(eq(ID), any(UUID.class))).thenAnswer(invocation ->
            rental(Rental.Status.PAYMENT_PENDING, invocation.getArgument(1))
        );

        Rental pending = service.requestPayment(TENANT, ID);

        assertThat(pending.status()).isEqualTo(Rental.Status.PAYMENT_PENDING);
        assertThat(pending.paymentId()).isNotNull().isNotEqualTo(failedPayment);
    }

    private void mockListing() {
        when(clients.getProperty(PROPERTY)).thenReturn(PropertyReply.newBuilder()
            .setPropertyId(PROPERTY.toString())
            .setOwnerId(OWNER.toString())
            .setDailyPriceCents(5000)
            .build());
    }

    private Rental rental(Rental.Status status, UUID paymentId) {
        return new Rental(ID, PROPERTY, OWNER, TENANT, START, END, 5000, 10000, status, paymentId, NOW);
    }
}

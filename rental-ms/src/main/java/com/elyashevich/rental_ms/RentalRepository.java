package com.elyashevich.rental_ms;

import com.elyashevich.internal.PaymentRequest;
import com.elyashevich.internal.PaymentResult;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
class RentalRepository {

    private static final String COLUMNS = """
        id, property_id, owner_id, tenant_id, start_date, end_date, daily_price_cents,
        total_cents, status, payment_id, created_at
        """;

    private static final RowMapper<Rental> RENTAL = (row, index) -> new Rental(
        row.getObject("id", UUID.class),
        row.getObject("property_id", UUID.class),
        row.getObject("owner_id", UUID.class),
        row.getObject("tenant_id", UUID.class),
        row.getObject("start_date", LocalDate.class),
        row.getObject("end_date", LocalDate.class),
        row.getLong("daily_price_cents"),
        row.getLong("total_cents"),
        Rental.Status.valueOf(row.getString("status")),
        row.getObject("payment_id", UUID.class),
        row.getTimestamp("created_at").toInstant()
    );

    private final JdbcTemplate jdbc;

    RentalRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Rental create(UUID property, UUID owner, UUID tenant, LocalDate start, LocalDate end, long price, long total) {
        return jdbc.queryForObject("""
            INSERT INTO rentals (id, property_id, owner_id, tenant_id, start_date, end_date,
                daily_price_cents, total_cents, status)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'RESERVED')
            RETURNING
            """ + COLUMNS, RENTAL, UUID.randomUUID(), property, owner, tenant, start, end, price, total);
    }

    List<Rental> list(UUID actor, long offset, int limit) {
        return jdbc.query("SELECT " + COLUMNS + """
            FROM rentals WHERE tenant_id = ? OR owner_id = ?
            ORDER BY created_at DESC, id LIMIT ? OFFSET ?
            """, RENTAL, actor, actor, limit, offset);
    }

    Optional<Rental> find(UUID id, UUID actor, boolean lock) {
        return jdbc.query("SELECT " + COLUMNS + """
            FROM rentals WHERE id = ? AND (tenant_id = ? OR owner_id = ?)
            """ + (lock ? "FOR UPDATE" : ""), RENTAL, id, actor, actor).stream().findFirst();
    }

    Rental cancel(UUID rentalId) {
        return jdbc.queryForObject("UPDATE rentals SET status = 'CANCELLED' WHERE id = ? RETURNING " + COLUMNS,
            RENTAL, rentalId);
    }

    Rental queuePayment(UUID rentalId, UUID paymentId) {
        Rental rental = jdbc.queryForObject("""
            UPDATE rentals SET status = 'PAYMENT_PENDING', payment_id = ? WHERE id = ? RETURNING
            """ + COLUMNS, RENTAL, paymentId, rentalId);
        jdbc.update("INSERT INTO payment_outbox (payment_id, rental_id) VALUES (?, ?)", paymentId, rentalId);
        return rental;
    }

    Optional<PaymentRequest> nextPayment() {
        return jdbc.query("""
            SELECT outbox.payment_id, rental.id, rental.tenant_id, rental.owner_id, rental.total_cents
            FROM payment_outbox outbox JOIN rentals rental ON rental.id = outbox.rental_id
            ORDER BY outbox.created_at, outbox.payment_id LIMIT 1 FOR UPDATE OF outbox SKIP LOCKED
            """, (row, index) -> new PaymentRequest(
                row.getObject("payment_id", UUID.class),
                row.getObject("id", UUID.class),
                row.getObject("tenant_id", UUID.class),
                row.getObject("owner_id", UUID.class),
                row.getLong("total_cents")
            )).stream().findFirst();
    }

    void deletePayment(UUID paymentId) {
        jdbc.update("DELETE FROM payment_outbox WHERE payment_id = ?", paymentId);
    }

    boolean applyPayment(PaymentResult result) {
        String status = result.paid() ? "PAID" : "RESERVED";
        return jdbc.update("""
            UPDATE rentals SET status = ? WHERE id = ? AND payment_id = ? AND status = 'PAYMENT_PENDING'
            """, status, result.rentalId(), result.paymentId()) == 1;
    }
}

package com.elyashevich.payment_ms;

import com.elyashevich.internal.PaymentRequest;
import com.elyashevich.internal.PaymentResult;
import com.elyashevich.utills.lock.DistributedLock;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class PaymentLedger {

    private static final Logger log = LoggerFactory.getLogger(PaymentLedger.class);

    private final JdbcClient jdbc;

    PaymentLedger(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    long balance(UUID user) {
        return jdbc.sql("SELECT cents FROM balances WHERE user_id = :user")
            .param("user", user)
            .query(Long.class)
            .optional()
            .orElse(0L);
    }

    @DistributedLock(key = "#user")
    @Transactional
    public long topUp(UUID user, UUID key, long amountCents) {
        createAndLockBalance(user);
        var existing = jdbc.sql("""
                SELECT amount_cents, balance_after_cents FROM balance_top_ups
                WHERE user_id = :user AND idempotency_key = :key
                """)
            .param("user", user)
            .param("key", key)
            .query((row, index) -> new TopUp(row.getLong("amount_cents"), row.getLong("balance_after_cents")))
            .optional();
        if (existing.isPresent()) {
            TopUp previous = existing.get();
            if (previous.amountCents() != amountCents) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key already used");
            }
            return previous.balanceAfterCents();
        }
        long balance = jdbc.sql("""
                UPDATE balances SET cents = cents + :amount WHERE user_id = :user RETURNING cents
                """)
            .param("user", user)
            .param("amount", amountCents)
            .query(Long.class)
            .single();
        jdbc.sql("""
                INSERT INTO balance_top_ups (user_id, idempotency_key, amount_cents, balance_after_cents)
                VALUES (:user, :key, :amount, :balance)
                """)
            .param("user", user)
            .param("key", key)
            .param("amount", amountCents)
            .param("balance", balance)
            .update();
        return balance;
    }

    @Transactional
    public void schedule(PaymentRequest request) {
        int delayMs = ThreadLocalRandom.current().nextInt(3000, 5001);
        int inserted = jdbc.sql("""
                INSERT INTO payment_attempts (id, rental_id, tenant_id, owner_id, amount_cents, due_at)
                VALUES (:id, :rental, :tenant, :owner, :amount,
                    CURRENT_TIMESTAMP + :delay * interval '1 millisecond')
                ON CONFLICT (id) DO NOTHING
                """)
            .param("id", request.paymentId())
            .param("rental", request.rentalId())
            .param("tenant", request.tenantId())
            .param("owner", request.ownerId())
            .param("amount", request.amountCents())
            .param("delay", delayMs)
            .update();
        if (inserted == 1) {
            log.info("Scheduled payment {} with delay {} ms", request.paymentId(), delayMs);
        }
    }

    @Transactional
    public boolean settleNextPayment() {
        var pending = jdbc.sql("""
                SELECT id, rental_id, tenant_id, owner_id, amount_cents
                FROM payment_attempts
                WHERE paid IS NULL AND due_at <= CURRENT_TIMESTAMP
                ORDER BY due_at, id
                LIMIT 1 FOR UPDATE SKIP LOCKED
                """)
            .query((row, index) -> new PaymentRequest(
                row.getObject("id", UUID.class),
                row.getObject("rental_id", UUID.class),
                row.getObject("tenant_id", UUID.class),
                row.getObject("owner_id", UUID.class),
                row.getLong("amount_cents")
            ))
            .optional();
        if (pending.isEmpty()) {
            return false;
        }
        PaymentRequest payment = pending.get();
        boolean paid = transfer(payment);
        jdbc.sql("UPDATE payment_attempts SET paid = :paid WHERE id = :id")
            .param("id", payment.paymentId())
            .param("paid", paid)
            .update();
        log.info("Settled payment {} with paid={}", payment.paymentId(), paid);
        return true;
    }

    @Transactional
    public boolean publishNextResult(PaymentPublisher publisher) {
        var pending = jdbc.sql("""
                SELECT id, rental_id, paid FROM payment_attempts
                WHERE paid IS NOT NULL AND published_at IS NULL
                ORDER BY due_at, id
                LIMIT 1 FOR UPDATE SKIP LOCKED
                """)
            .query((row, index) -> new PaymentResult(
                row.getObject("id", UUID.class),
                row.getObject("rental_id", UUID.class),
                row.getBoolean("paid")
            ))
            .optional();
        if (pending.isEmpty()) {
            return false;
        }
        PaymentResult result = pending.get();
        publisher.publish(result);
        jdbc.sql("UPDATE payment_attempts SET published_at = CURRENT_TIMESTAMP WHERE id = :id")
            .param("id", result.paymentId())
            .update();
        return true;
    }

    private boolean transfer(PaymentRequest payment) {
        UUID tenant = payment.tenantId();
        UUID owner = payment.ownerId();
        // Every transfer acquires both account locks in the same order.
        if (tenant.compareTo(owner) < 0) {
            createAndLockBalance(tenant);
            createAndLockBalance(owner);
        } else {
            createAndLockBalance(owner);
            createAndLockBalance(tenant);
        }
        int debited = jdbc.sql("""
                UPDATE balances SET cents = cents - :amount WHERE user_id = :user AND cents >= :amount
                """)
            .param("user", tenant)
            .param("amount", payment.amountCents())
            .update();
        if (debited == 0) {
            return false;
        }
        jdbc.sql("UPDATE balances SET cents = cents + :amount WHERE user_id = :user")
            .param("user", owner)
            .param("amount", payment.amountCents())
            .update();
        return true;
    }

    private void createAndLockBalance(UUID user) {
        jdbc.sql("INSERT INTO balances (user_id) VALUES (:user) ON CONFLICT (user_id) DO NOTHING")
            .param("user", user)
            .update();
        jdbc.sql("SELECT user_id FROM balances WHERE user_id = :user FOR UPDATE")
            .param("user", user)
            .query(UUID.class)
            .single();
    }

    private record TopUp(long amountCents, long balanceAfterCents) {
    }
}

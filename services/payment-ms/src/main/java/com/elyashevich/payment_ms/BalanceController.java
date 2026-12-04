package com.elyashevich.payment_ms;

import com.elyashevich.utills.audit.AuditContext;
import com.elyashevich.utills.audit.LogAudit;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/balance")
class BalanceController {

    private final PaymentLedger ledger;

    BalanceController(PaymentLedger ledger) {
        this.ledger = ledger;
    }

    @GetMapping
    Balance balance(@AuthenticationPrincipal UUID user) {
        return new Balance(ledger.balance(user), "USD");
    }

    @PostMapping("/top-ups")
    @LogAudit("BALANCE_TOP_UP")
    Balance topUp(
        @AuthenticationPrincipal UUID user,
        @RequestHeader("Idempotency-Key") UUID key,
        @Valid @RequestBody TopUp request
    ) {
        AuditContext.actorId(user.toString());
        AuditContext.targetId(key.toString());
        return new Balance(ledger.topUp(user, key, request.amountCents()), "USD");
    }

    record Balance(long balanceCents, String currency) {
    }

    record TopUp(@Positive @Max(100_000_000) long amountCents) {
    }
}

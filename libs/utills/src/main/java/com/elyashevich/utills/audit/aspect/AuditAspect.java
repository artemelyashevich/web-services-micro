package com.elyashevich.utills.audit.aspect;

import com.elyashevich.utills.audit.AuditContext;
import com.elyashevich.utills.audit.AuditEvent;
import com.elyashevich.utills.audit.AuditPublisher;
import com.elyashevich.utills.audit.LogAudit;
import java.time.Duration;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;

@Slf4j
@Aspect
public class AuditAspect {
    private final AuditPublisher publisher;
    private final Duration eventTtl;

    public AuditAspect(AuditPublisher publisher, Duration eventTtl) {
        this.publisher = publisher;
        this.eventTtl = eventTtl;
    }

    @Around(value = "@annotation(logAudit)", argNames = "joinPoint,logAudit")
    public Object around(ProceedingJoinPoint joinPoint, LogAudit logAudit) throws Throwable {
        AuditContext.Frame frame = AuditContext.push();
        try {
            Object result = joinPoint.proceed();
            publish(logAudit.value(), frame, AuditEvent.Outcome.SUCCESS);
            return result;
        } catch (Throwable throwable) {
            publish(logAudit.value(), frame, AuditEvent.Outcome.FAILURE);
            throw throwable;
        } finally {
            AuditContext.pop();
        }
    }

    private void publish(String action, AuditContext.Frame frame, AuditEvent.Outcome outcome) {
        try {
            long now = System.currentTimeMillis();
            AuditEvent event = new AuditEvent(UUID.randomUUID(), action, frame.getActorId(), frame.getTargetId(),
                outcome, frame.getMetadata(), now, now + eventTtl.toMillis());
            publisher.publish(event);
        } catch (Exception exception) {
            log.warn("Failed to publish audit event for action {}", action, exception);
        }
    }
}

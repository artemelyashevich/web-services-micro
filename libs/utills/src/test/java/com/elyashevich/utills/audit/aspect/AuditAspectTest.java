package com.elyashevich.utills.audit.aspect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.elyashevich.utills.audit.AuditContext;
import com.elyashevich.utills.audit.AuditEvent;
import com.elyashevich.utills.audit.AuditPublisher;
import com.elyashevich.utills.audit.LogAudit;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

class AuditAspectTest {
    private final AuditPublisher publisher = mock(AuditPublisher.class);
    private final AuditAspect aspect = new AuditAspect(publisher, Duration.ofMinutes(5));

    interface Target {
        String call(String targetId);

        String fail(String targetId);
    }

    static class TargetImpl implements Target {
        @Override
        @LogAudit("SOME_ACTION")
        public String call(String targetId) {
            AuditContext.targetId(targetId);
            return "ok";
        }

        @Override
        @LogAudit("SOME_ACTION")
        public String fail(String targetId) {
            AuditContext.targetId(targetId);
            throw new IllegalStateException("boom");
        }
    }

    private Target proxy() {
        AspectJProxyFactory factory = new AspectJProxyFactory(new TargetImpl());
        factory.addAspect(aspect);
        return factory.getProxy();
    }

    @Test
    void successfulCallPublishesASuccessEventWithoutBreakingTheResult() {
        assertEquals("ok", proxy().call("target-1"));
        ArgumentCaptor<AuditEvent> event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(publisher).publish(event.capture());
        assertEquals("SOME_ACTION", event.getValue().action());
        assertEquals("target-1", event.getValue().targetId());
        assertEquals(AuditEvent.Outcome.SUCCESS, event.getValue().outcome());
    }

    @Test
    void failingCallPublishesAFailureEventAndStillThrows() {
        assertThrows(IllegalStateException.class, () -> proxy().fail("target-2"));
        ArgumentCaptor<AuditEvent> event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(publisher).publish(event.capture());
        assertEquals(AuditEvent.Outcome.FAILURE, event.getValue().outcome());
        assertEquals("target-2", event.getValue().targetId());
    }

    @Test
    void publisherFailureIsSwallowedAndNeverBreaksTheBusinessMethod() {
        doThrow(new RuntimeException("broker down")).when(publisher).publish(any());
        assertEquals("ok", proxy().call("target-3"));
    }
}

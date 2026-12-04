package com.elyashevich.utills.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
import org.junit.jupiter.api.Test;

class AuditContextTest {

    @Test
    void settersOutsideAnActiveFrameAreSilentlyDiscarded() {
        AuditContext.actorId("actor");
        AuditContext.targetId("target");
        AuditContext.metadata("key", "value");
    }

    @Test
    void pushedFrameCapturesValuesSetThroughStaticAccessors() {
        AuditContext.Frame frame = AuditContext.push();
        try {
            AuditContext.actorId("actor-1");
            AuditContext.targetId("target-1");
            AuditContext.metadata("amount", 100);

            assertEquals("actor-1", frame.getActorId());
            assertEquals("target-1", frame.getTargetId());
            assertEquals(Map.of("amount", 100), frame.getMetadata());
        } finally {
            AuditContext.pop();
        }
    }

    @Test
    void reentrantFramesAreIsolatedFromEachOther() {
        AuditContext.Frame outer = AuditContext.push();
        AuditContext.targetId("outer-target");
        try {
            AuditContext.Frame inner = AuditContext.push();
            try {
                AuditContext.targetId("inner-target");
                assertEquals("inner-target", inner.getTargetId());
            } finally {
                AuditContext.pop();
            }
            assertEquals("outer-target", outer.getTargetId());
        } finally {
            AuditContext.pop();
        }
    }

    @Test
    void valuesSetAfterTheFrameIsPoppedDoNotLeakIntoIt() {
        AuditContext.Frame frame = AuditContext.push();
        AuditContext.pop();
        AuditContext.actorId("after-pop");
        assertNull(frame.getActorId());
    }
}

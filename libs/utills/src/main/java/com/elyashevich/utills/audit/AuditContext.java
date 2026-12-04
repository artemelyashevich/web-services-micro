package com.elyashevich.utills.audit;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;

public final class AuditContext {
    private static final ThreadLocal<Deque<Frame>> FRAMES = ThreadLocal.withInitial(ArrayDeque::new);

    private AuditContext() {}

    public static void actorId(String id) {
        frame().actorId = id;
    }

    public static void targetId(String id) {
        frame().targetId = id;
    }

    public static void metadata(String key, Object value) {
        frame().metadata.put(key, value);
    }

    public static Frame push() {
        Frame frame = new Frame();
        FRAMES.get().push(frame);
        return frame;
    }

    public static void pop() {
        Deque<Frame> stack = FRAMES.get();
        if (!stack.isEmpty()) {
            stack.pop();
        }
        if (stack.isEmpty()) {
            FRAMES.remove();
        }
    }

    // No active @LogAudit frame (e.g. called outside the aspect, such as in a unit test): discard silently.
    private static Frame frame() {
        Frame top = FRAMES.get().peek();
        return top == null ? new Frame() : top;
    }

    public static final class Frame {
        private String actorId;
        private String targetId;
        private final Map<String, Object> metadata = new LinkedHashMap<>();

        public String getActorId() {
            return actorId;
        }

        public String getTargetId() {
            return targetId;
        }

        public Map<String, Object> getMetadata() {
            return Collections.unmodifiableMap(metadata);
        }
    }
}

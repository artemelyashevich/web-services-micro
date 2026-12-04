package com.elyashevich.utills.audit;

public final class AuditTopology {
    public static final String EXCHANGE = "audit";
    public static final String QUEUE = "audit.events";
    public static final String ROUTING_KEY = "audit";
    public static final String DEAD_QUEUE = "audit.dead";

    private AuditTopology() {}
}

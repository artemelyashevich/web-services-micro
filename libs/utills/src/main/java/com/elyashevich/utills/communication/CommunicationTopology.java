package com.elyashevich.utills.communication;

public final class CommunicationTopology {
    public static final String EXCHANGE = "communication";
    public static final String OTP_QUEUE = "communication.otp";
    public static final String OTP_ROUTING_KEY = "otp";
    public static final String NOTIFICATION_QUEUE = "communication.notifications";
    public static final String NOTIFICATION_ROUTING_KEY = "notification";
    public static final String DEAD_QUEUE = "communication.dead";

    private CommunicationTopology() {}
}

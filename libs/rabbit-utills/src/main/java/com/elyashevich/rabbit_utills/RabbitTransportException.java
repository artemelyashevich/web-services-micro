package com.elyashevich.rabbit_utills;

/** A transport failure with an uncertain delivery outcome; intentionally carries no payload or cause. */
public class RabbitTransportException extends RuntimeException {
    public RabbitTransportException() {
        super("RabbitMQ operation failed");
    }
}

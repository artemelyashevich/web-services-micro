package com.elyashevich.rabbit_utills;

public class RabbitTransportException extends RuntimeException {
    public RabbitTransportException() {
        super("RabbitMQ operation failed");
    }
}

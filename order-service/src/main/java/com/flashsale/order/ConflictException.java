package com.flashsale.order;

public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}

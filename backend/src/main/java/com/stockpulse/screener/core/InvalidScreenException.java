package com.stockpulse.screener.core;

/** A screen that breaks a rule of {@link ScreenRules}. The message is written for the end user. */
public class InvalidScreenException extends IllegalArgumentException {

    public InvalidScreenException(String message) {
        super(message);
    }
}

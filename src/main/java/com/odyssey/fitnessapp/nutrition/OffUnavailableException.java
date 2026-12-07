package com.odyssey.fitnessapp.nutrition;

/** Open Food Facts could not answer (down, slow, rate-limited by us or by them, unparseable). */
public class OffUnavailableException extends RuntimeException {
    public OffUnavailableException(String message) {
        super(message);
    }

    public OffUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}

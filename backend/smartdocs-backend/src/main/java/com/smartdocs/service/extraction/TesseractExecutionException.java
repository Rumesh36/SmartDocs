package com.smartdocs.service.extraction;

public class TesseractExecutionException extends RuntimeException {

    public enum Reason {
        NOT_AVAILABLE,
        TIMEOUT,
        FAILED
    }

    private final Reason reason;

    public TesseractExecutionException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public TesseractExecutionException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}

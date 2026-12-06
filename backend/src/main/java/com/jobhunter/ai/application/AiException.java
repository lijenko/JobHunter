package com.jobhunter.ai.application;

public class AiException extends RuntimeException {
    public enum Kind {
        UNAVAILABLE,
        BUDGET_EXCEEDED,
        PROVIDER_ERROR,
        INVALID_OUTPUT
    }

    private final Kind kind;

    public AiException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public AiException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}

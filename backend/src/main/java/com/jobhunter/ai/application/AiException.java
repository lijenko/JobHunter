package com.jobhunter.ai.application;

/** Erros da camada de IA, mapeados para respostas HTTP claras. */
public class AiException extends RuntimeException {

    public enum Kind {
        /** IA desligada ou sem chave (503). */
        UNAVAILABLE,
        /** Limite diário de tokens atingido (429). */
        BUDGET_EXCEEDED,
        /** Provedor recusou ou falhou (502). */
        PROVIDER_ERROR,
        /** Resposta fora do formato esperado (502). */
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

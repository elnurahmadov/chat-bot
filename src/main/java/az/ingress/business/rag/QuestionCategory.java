package az.ingress.business.rag;

/**
 * Category of a question no document matched (see {@code prompts/classify-question-system.st}).
 */
public enum QuestionCategory {
    /**
     * About the bank — forwarded to an operator.
     */
    BANK_RELATED,
    /**
     * Not about the bank — fixed refusal.
     */
    NOT_BANK_RELATED,
    /**
     * Greeting, thanks or goodbye — fixed polite reply.
     */
    SMALL_TALK
}

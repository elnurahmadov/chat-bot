package az.ingress.core.enums;

/**
 * Category of a question no document matched (see {@code prompts/classify-question-system.st}). The prompt checks the
 * labels in this order: ABUSIVE, GOODBYE, THANKS, SMALL_TALK, ABOUT_ASSISTANT, NOT_BANK_RELATED, BANK_RELATED.
 */
public enum QuestionCategory {
    /**
     * About the bank — searched again together with the previous customer question, otherwise forwarded to an operator.
     */
    BANK_RELATED,
    /**
     * Not about the bank — fixed refusal, naming the topic of the message when the classifier gave one.
     */
    NOT_BANK_RELATED,
    /**
     * Only swearing, insults or anger, no question about the bank — fixed calm apology; no handoff, the conversation stays
     * open.
     */
    ABUSIVE,
    /**
     * The customer ends the conversation ("hələlik", "thanks, bye") — fixed goodbye; the conversation is closed
     * ({@link CloseReason#CUSTOMER_ENDED}) and the customer is asked for a rating.
     */
    GOODBYE,
    /**
     * Only thanks, no goodbye — fixed reply; the conversation stays open.
     */
    THANKS,
    /**
     * Only a greeting — fixed polite reply.
     */
    SMALL_TALK,
    /**
     * About the assistant itself ("what can you answer?") — fixed reply on what the assistant helps with.
     */
    ABOUT_ASSISTANT
}

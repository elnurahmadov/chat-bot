package az.ingress.business.service;

import az.ingress.business.dto.ChatMessageResponse;
import az.ingress.business.dto.ConversationRatingResponse;
import az.ingress.business.dto.ConversationResponse;
import az.ingress.business.dto.CurrentConversationResponse;
import az.ingress.business.dto.RateConversationRequest;
import az.ingress.core.entity.ChatMessage;
import az.ingress.core.security.CustomerContext;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Conversations of the current customer. A customer has at most one open conversation and can only see their own;
 * someone else's conversation is reported as not found. Time rules are applied on every call (see
 * {@code ConversationLifecycle}).
 */
public interface ConversationService {

    /**
     * Called when the customer opens the chat: returns the open conversation, or the last closed one while it is still
     * visible (so the UI can show why it ended), otherwise starts a new conversation. Parallel calls of one customer
     * never create two open conversations.
     */
    CurrentConversationResponse openCurrent(CustomerContext customer);

    /**
     * "Start a new conversation" button: only allowed when the customer has no open conversation (409 otherwise).
     */
    CurrentConversationResponse startNew(CustomerContext customer);

    /**
     * An own conversation that is open or closed less than {@code closed-view-duration} ago.
     */
    ConversationResponse get(CustomerContext customer, UUID id);

    /**
     * Messages of an own visible conversation, oldest first, without sources.
     */
    List<ChatMessageResponse> getMessages(CustomerContext customer, UUID id);

    /**
     * 1-5 star rating of a conversation with the AI. An open AI conversation is closed (reason RATED). A conversation
     * the customer ended by saying goodbye (CLOSED, CUSTOMER_ENDED) can be rated once while it is visible to the
     * customer ({@code closed-view-duration}); it stays closed with its reason. Not allowed after the conversation was
     * handed off to an operator (409), for other closed conversations, a second time or after the view period (409
     * "closed"). The comment is PII-masked before it is stored.
     */
    ConversationRatingResponse rate(CustomerContext customer, UUID id, RateConversationRequest request);

    /**
     * Used by the chat flow: checks that the conversation is open, loads its recent AI-phase history and stores the
     * already PII-masked question.
     */
    ChatTurn startTurn(CustomerContext customer, UUID conversationId, String maskedQuestion);

    /**
     * Used by the chat flow: stores the AI answer with its audit data — also when the AI session ran out while the answer
     * was being generated.
     */
    ChatMessage saveAnswer(UUID conversationId, AnswerRecord answer);

    /**
     * Used by the chat flow when the customer says goodbye: stores the reply and closes the conversation at once
     * (reason CUSTOMER_ENDED, closed by the customer) if it is still with the AI. A conversation that has meanwhile
     * expired, been handed off or closed keeps its status; the reply is stored anyway.
     */
    ChatMessage saveAnswerAndEnd(UUID conversationId, String customerId, AnswerRecord answer);

    /**
     * Used by the chat flow: hands the conversation off to the operators (once — later handoffs keep the queue position)
     * and stores the notice for the customer with the audit data of the AI call. Empty if the conversation has been
     * closed in the meantime.
     */
    Optional<ChatMessage> handOff(UUID conversationId, AnswerRecord notice);
}

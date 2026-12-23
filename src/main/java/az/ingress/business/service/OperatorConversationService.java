package az.ingress.business.service;

import az.ingress.business.dto.MessageDetailResponse;
import az.ingress.business.dto.OperatorConversationResponse;
import az.ingress.business.dto.OperatorReplyRequest;
import az.ingress.core.security.OperatorContext;

import java.util.List;
import java.util.UUID;

/**
 * Operators' work on conversations the AI could not answer. A waiting conversation is visible to every operator; once
 * taken it is visible to and can be answered by that operator only.
 */
public interface OperatorConversationService {

    /**
     * Conversations waiting for an operator, oldest handoff first.
     */
    List<OperatorConversationResponse> listWaiting(OperatorContext operator);

    /**
     * Conversations taken by the operator, oldest handoff first. Conversations closed for the customer's inactivity are
     * left out.
     */
    List<OperatorConversationResponse> listMine(OperatorContext operator);

    /**
     * The whole conversation (AI phase included) with sources — for a waiting or an own conversation.
     */
    List<MessageDetailResponse> getMessages(OperatorContext operator, UUID id);

    /**
     * Takes a waiting conversation. Only the first of several operators succeeds; the others get 409.
     */
    OperatorConversationResponse take(OperatorContext operator, UUID id);

    /**
     * Puts an own conversation back into the queue.
     */
    OperatorConversationResponse release(OperatorContext operator, UUID id);

    /**
     * Replies to the customer in an own conversation; the conversation stays open.
     */
    MessageDetailResponse reply(OperatorContext operator, UUID id, OperatorReplyRequest request);

    /**
     * Closes an own conversation (reason OPERATOR_CLOSED).
     */
    OperatorConversationResponse close(OperatorContext operator, UUID id);
}

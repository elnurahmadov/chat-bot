package az.ingress.business.mapper;

import az.ingress.business.dto.AdminConversationResponse;
import az.ingress.business.dto.ChatMessageResponse;
import az.ingress.business.dto.ConversationRatingResponse;
import az.ingress.business.dto.ConversationResponse;
import az.ingress.business.dto.MessageDetailResponse;
import az.ingress.business.dto.OperatorConversationResponse;
import az.ingress.business.dto.SourceResponse;
import az.ingress.core.entity.ChatMessage;
import az.ingress.core.entity.ChatMessageSource;
import az.ingress.core.entity.Conversation;
import az.ingress.core.entity.ConversationHistoryView;
import az.ingress.core.entity.ConversationRating;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper
public interface ConversationMapper {

    ConversationResponse toResponse(Conversation conversation);

    ChatMessageResponse toResponse(ChatMessage message);

    List<ChatMessageResponse> toMessageResponses(List<ChatMessage> messages);

    MessageDetailResponse toDetailResponse(ChatMessage message);

    List<MessageDetailResponse> toDetailResponses(List<ChatMessage> messages);

    @Mapping(target = "customerId", source = "employeeUsername")
    OperatorConversationResponse toOperatorResponse(Conversation conversation);

    List<OperatorConversationResponse> toOperatorResponses(List<Conversation> conversations);

    @Mapping(target = "ratingStars", ignore = true)
    @Mapping(target = "ratingComment", ignore = true)
    AdminConversationResponse toAdminResponse(ConversationHistoryView conversation);

    @Mapping(target = "conversationId", source = "conversation.id")
    ConversationRatingResponse toRatingResponse(ConversationRating rating);

    default List<SourceResponse> toSources(List<ChatMessageSource> sources) {
        return SourceResponse.distinctByDocument(sources);
    }
}

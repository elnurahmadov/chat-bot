package az.ingress.business.mapper;

import az.ingress.business.dto.ChatMessageResponse;
import az.ingress.business.dto.ConversationResponse;
import az.ingress.business.dto.SourceResponse;
import az.ingress.core.entity.ChatMessage;
import az.ingress.core.entity.ChatMessageSource;
import az.ingress.core.entity.Conversation;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper
public interface ConversationMapper {

    ConversationResponse toResponse(Conversation conversation);

    List<ConversationResponse> toResponses(List<Conversation> conversations);

    ChatMessageResponse toResponse(ChatMessage message);

    List<ChatMessageResponse> toMessageResponses(List<ChatMessage> messages);

    default List<SourceResponse> toSources(List<ChatMessageSource> sources) {
        return SourceResponse.distinctByDocument(sources);
    }
}

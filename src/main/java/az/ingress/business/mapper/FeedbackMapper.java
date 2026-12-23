package az.ingress.business.mapper;

import az.ingress.business.dto.FeedbackResponse;
import az.ingress.core.entity.Feedback;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface FeedbackMapper {

    @Mapping(target = "messageId", source = "chatMessage.id")
    FeedbackResponse toResponse(Feedback feedback);
}

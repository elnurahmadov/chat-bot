package az.ingress.business.mapper;

import az.ingress.business.dto.DocumentResponse;
import az.ingress.core.entity.Document;
import org.mapstruct.Mapper;

@Mapper
public interface DocumentMapper {

    DocumentResponse toResponse(Document document, boolean fileAvailable);
}

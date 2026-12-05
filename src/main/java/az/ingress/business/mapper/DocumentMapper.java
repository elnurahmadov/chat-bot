package az.ingress.business.mapper;

import az.ingress.business.dto.DocumentResponse;
import az.ingress.core.entity.Document;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper
public interface DocumentMapper {

    DocumentResponse toResponse(Document document);

    List<DocumentResponse> toResponses(List<Document> documents);
}

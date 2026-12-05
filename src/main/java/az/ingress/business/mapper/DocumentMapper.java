package az.ingress.business.mapper;

import az.ingress.business.dto.DocumentResponse;
import az.ingress.core.entity.Document;
import java.util.List;
import org.mapstruct.Mapper;

@Mapper
public interface DocumentMapper {

    DocumentResponse toResponse(Document document);

    List<DocumentResponse> toResponses(List<Document> documents);
}

package az.ingress.business.repository;

import az.ingress.core.entity.Document;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentRepository extends JpaRepository<Document, UUID> {

    Optional<Document> findFirstByContentHash(String contentHash);

    List<Document> findAllByOrderByCreatedAtDesc();
}

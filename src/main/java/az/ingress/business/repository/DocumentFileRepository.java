package az.ingress.business.repository;

import az.ingress.core.entity.DocumentFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface DocumentFileRepository extends JpaRepository<DocumentFile, UUID> {

    Optional<DocumentFile> findByDocumentId(UUID documentId);

    /**
     * Which of the given documents have a stored file (documents uploaded before files were stored have none).
     */
    @Query("select f.documentId from DocumentFile f where f.documentId in :documentIds")
    Set<UUID> findDocumentIdsWithFile(@Param("documentIds") Collection<UUID> documentIds);
}

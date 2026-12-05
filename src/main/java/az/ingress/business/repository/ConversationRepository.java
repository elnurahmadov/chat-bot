package az.ingress.business.repository;

import az.ingress.core.entity.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    List<Conversation> findAllByEmployeeUsernameOrderByUpdatedAtDesc(String employeeUsername);

    Optional<Conversation> findByIdAndEmployeeUsername(UUID id, String employeeUsername);
}

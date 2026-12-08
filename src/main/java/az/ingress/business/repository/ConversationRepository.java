package az.ingress.business.repository;

import az.ingress.core.entity.Conversation;
import az.ingress.core.entity.ConversationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    /**
     * Id of the customer's latest conversation — the open one if there is any (at most one is open). Only the id, so
     * that the row is loaded fresh by the locking query.
     */
    @Query("select c.id from Conversation c where c.employeeUsername = :customerId order by c.createdAt desc, c.id desc limit 1")
    Optional<UUID> findLatestId(@Param("customerId") String customerId);

    /**
     * Row lock: serializes the status changes of one conversation (questions, handoff, take, reply, close, rating).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Conversation> findWithLockById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Conversation> findWithLockByIdAndEmployeeUsername(UUID id, String employeeUsername);

    /**
     * The operator queue, oldest handoff first.
     */
    List<Conversation> findAllByStatusOrderByHandedOffAtAsc(ConversationStatus status);

    List<Conversation> findAllByStatusAndOperatorUsernameOrderByHandedOffAtAsc(ConversationStatus status, String operatorUsername);
}

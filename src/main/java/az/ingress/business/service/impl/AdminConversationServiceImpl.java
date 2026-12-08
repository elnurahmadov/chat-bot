package az.ingress.business.service.impl;

import az.ingress.business.dto.AdminConversationResponse;
import az.ingress.business.dto.MessageDetailResponse;
import az.ingress.business.mapper.ConversationMapper;
import az.ingress.business.repository.ChatMessageRepository;
import az.ingress.business.repository.ConversationHistoryViewRepository;
import az.ingress.business.service.AdminConversationService;
import az.ingress.core.exception.ConversationNotFoundException;
import az.ingress.core.security.AdminContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminConversationServiceImpl implements AdminConversationService {

    private final ConversationHistoryViewRepository historyRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ConversationMapper conversationMapper;

    @Override
    public Page<AdminConversationResponse> list(AdminContext admin, Pageable pageable) {
        return historyRepository.findAllByOrderByCreatedAtDesc(pageable).map(conversationMapper::toAdminResponse);
    }

    @Override
    public List<MessageDetailResponse> getMessages(AdminContext admin, UUID id) {
        if (!historyRepository.existsById(id)) {
            throw new ConversationNotFoundException(id);
        }
        return conversationMapper.toDetailResponses(chatMessageRepository.findAllByConversationIdOrderByCreatedAtAsc(id));
    }
}

package az.ingress.business.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import az.ingress.business.dto.ConversationResponse;
import az.ingress.business.dto.CreateConversationRequest;
import az.ingress.business.mapper.ConversationMapperImpl;
import az.ingress.business.repository.ChatMessageRepository;
import az.ingress.business.repository.ConversationRepository;
import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.entity.Conversation;
import az.ingress.core.exception.ConversationNotFoundException;
import az.ingress.core.security.EmployeeContext;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ConversationServiceImplTest {

    private static final EmployeeContext EMPLOYEE = new EmployeeContext("emp.one");

    @Mock
    private ConversationRepository conversationRepository;

    @Mock
    private ChatMessageRepository chatMessageRepository;

    private ConversationServiceImpl service;

    @BeforeEach
    void setUp() {
        ChatbotProperties properties = new ChatbotProperties(
                new ChatbotProperties.Rag(5, 0.5),
                new ChatbotProperties.Chat(6),
                new ChatbotProperties.Guardrail(500, 5),
                new ChatbotProperties.Ingestion(500, 50, "INTERNAL", "bge-m3"),
                new ChatbotProperties.Access(List.of("INTERNAL")));
        service = new ConversationServiceImpl(conversationRepository, chatMessageRepository, new ConversationMapperImpl(), properties);
    }

    @Test
    void createAssignsCurrentEmployeeAsOwner() {
        when(conversationRepository.saveAndFlush(any(Conversation.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ConversationResponse response = service.create(EMPLOYEE, new CreateConversationRequest("Məzuniyyət"));

        assertThat(response.title()).isEqualTo("Məzuniyyət");
        verify(conversationRepository).saveAndFlush(org.mockito.ArgumentMatchers.argThat(c -> "emp.one".equals(c.getEmployeeUsername())));
    }

    @Test
    void createWithoutBodyHasNoTitle() {
        when(conversationRepository.saveAndFlush(any(Conversation.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(service.create(EMPLOYEE, null).title()).isNull();
    }

    @Test
    void deleteMarksConversationAsDeleted() {
        UUID id = UUID.randomUUID();
        Conversation conversation = new Conversation();
        when(conversationRepository.findByIdAndEmployeeUsername(id, "emp.one")).thenReturn(Optional.of(conversation));

        service.delete(EMPLOYEE, id);

        assertThat(conversation.isDeleted()).isTrue();
        assertThat(conversation.getDeletedBy()).isEqualTo("emp.one");
        assertThat(conversation.getDeletedAt()).isNotNull();
    }

    @Test
    void foreignOrMissingConversationIsNotFound() {
        UUID id = UUID.randomUUID();
        when(conversationRepository.findByIdAndEmployeeUsername(id, "emp.one")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getMessages(EMPLOYEE, id)).isInstanceOf(ConversationNotFoundException.class);
        verify(chatMessageRepository, never()).findAllByConversationIdOrderByCreatedAtAsc(any());
    }
}

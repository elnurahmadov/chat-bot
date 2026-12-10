package az.ingress.business.service.impl;

import az.ingress.business.dto.AdminConversationFilterCountsResponse;
import az.ingress.business.dto.AdminConversationResponse;
import az.ingress.business.dto.AdminMessageResponse;
import az.ingress.business.dto.UnansweredQuestionResponse;
import az.ingress.business.mapper.ConversationMapper;
import az.ingress.business.repository.ChatMessageRepository;
import az.ingress.business.repository.ConversationHistoryViewRepository;
import az.ingress.business.repository.ConversationRatingRepository;
import az.ingress.business.repository.FeedbackRepository;
import az.ingress.business.service.AdminConversationService;
import az.ingress.core.entity.ChatMessage;
import az.ingress.core.entity.ConversationHistoryView;
import az.ingress.core.entity.ConversationRating;
import az.ingress.core.entity.Feedback;
import az.ingress.core.enums.AdminConversationFilter;
import az.ingress.core.enums.FeedbackRating;
import az.ingress.core.exception.ConversationNotFoundException;
import az.ingress.core.security.AdminContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static java.util.Locale.ROOT;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminConversationServiceImpl implements AdminConversationService {

    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern TRAILING_PUNCTUATION = Pattern.compile("[\\s?!.…]+$");

    private final ConversationHistoryViewRepository historyRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ConversationRatingRepository ratingRepository;
    private final FeedbackRepository feedbackRepository;
    private final ConversationMapper conversationMapper;

    /**
     * Letter case, repeated or surrounding spaces and the punctuation at the end do not make a question different.
     */
    static String normalize(String question) {
        String text = SPACES.matcher(question.strip()).replaceAll(" ").toLowerCase(ROOT);
        return TRAILING_PUNCTUATION.matcher(text).replaceAll("");
    }

    @Override
    public Page<AdminConversationResponse> list(AdminContext admin, AdminConversationFilter filter, Pageable pageable) {
        Page<ConversationHistoryView> page = filter == null
            ? historyRepository.findAllByOrderByCreatedAtDesc(pageable)
            : switch (filter) {
            case HANDED_OFF -> historyRepository.findHandedOff(pageable);
            case NEGATIVE_FEEDBACK -> historyRepository.findWithNegativeFeedback(pageable);
            case LOW_RATING -> historyRepository.findWithLowRating(pageable);
        };

        List<UUID> ids = page.getContent().stream().map(ConversationHistoryView::getId).toList();
        Map<UUID, ConversationRating> ratings = ids.isEmpty() ? Map.of()
            : ratingRepository.findAllByConversationIdIn(ids).stream()
            .collect(Collectors.toMap(ConversationRating::getConversationId, Function.identity(), (first, second) -> first));
        return page.map(conversation -> {
            AdminConversationResponse response = conversationMapper.toAdminResponse(conversation);
            ConversationRating rating = ratings.get(conversation.getId());
            return rating == null ? response : response.withRating(rating.getStars(), rating.getComment());
        });
    }

    @Override
    public AdminConversationFilterCountsResponse filterCounts(AdminContext admin) {
        return new AdminConversationFilterCountsResponse(
            historyRepository.countHandedOff(),
            groupUnansweredQuestions().size(),
            historyRepository.countWithNegativeFeedback(),
            historyRepository.countWithLowRating());
    }

    @Override
    public Page<UnansweredQuestionResponse> unansweredQuestions(AdminContext admin, Pageable pageable) {
        List<UnansweredQuestionResponse> all = groupUnansweredQuestions();
        int from = (int) Math.min(pageable.getOffset(), all.size());
        int to = Math.min(from + pageable.getPageSize(), all.size());
        return new PageImpl<>(all.subList(from, to), pageable, all.size());
    }

    @Override
    public List<AdminMessageResponse> getMessages(AdminContext admin, UUID id) {
        if (!historyRepository.existsById(id)) {
            throw new ConversationNotFoundException(id);
        }
        List<ChatMessage> messages = chatMessageRepository.findAllByConversationIdOrderByCreatedAtAsc(id);
        Set<UUID> unanswered = messages.stream()
            .map(ChatMessage::getUnansweredQuestionId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
        // At most one active feedback per answer (unique index), so the map keys are unique
        Map<UUID, Feedback> notHelpful = messages.isEmpty() ? Map.of()
            : feedbackRepository.findAllByChatMessageIdInAndRating(messages.stream().map(ChatMessage::getId).toList(), FeedbackRating.DOWN)
            .stream()
            .collect(Collectors.toMap(feedback -> feedback.getChatMessage().getId(), Function.identity()));
        return messages.stream()
            .map(message -> {
                Feedback negative = notHelpful.get(message.getId());
                return AdminMessageResponse.of(conversationMapper.toDetailResponse(message), unanswered.contains(message.getId()),
                    negative != null, negative == null ? null : negative.getComment());
            })
            .toList();
    }

    /**
     * All questions the AI found no answer to, grouped by {@link #normalize(String)}: most often asked first, then the
     * most recently asked. Each group shows the wording it was last asked with.
     */
    private List<UnansweredQuestionResponse> groupUnansweredQuestions() {
        return chatMessageRepository.findUnansweredQuestions().stream()
            .collect(Collectors.groupingBy(question -> normalize(question.getContent())))
            .values().stream()
            .map(group -> {
                ChatMessageRepository.UnansweredQuestion last = group.stream()
                    .max(Comparator.comparing(ChatMessageRepository.UnansweredQuestion::getCreatedAt))
                    .orElseThrow();
                return new UnansweredQuestionResponse(last.getContent(), group.size(), last.getCreatedAt());
            })
            .sorted(Comparator.comparingLong(UnansweredQuestionResponse::timesAsked).reversed()
                .thenComparing(UnansweredQuestionResponse::lastAskedAt, Comparator.reverseOrder()))
            .toList();
    }
}

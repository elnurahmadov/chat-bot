package az.ingress.business.guardrail;

import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.exception.TooManyQuestionsException;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Limits how many questions one employee can have "in flight" (sent, not yet answered) at the same time.
 * In-memory: correct for a single instance. Multi-instance deployments need a shared counter.
 */
@Component
public class InFlightQuestionLimiter {

    private final ConcurrentHashMap<String, AtomicInteger> inFlight = new ConcurrentHashMap<>();
    private final int maxInFlight;

    public InFlightQuestionLimiter(ChatbotProperties properties) {
        this.maxInFlight = properties.guardrail().maxInFlightQuestions();
    }

    /**
     * Reserves a slot; close the returned permit when the answer is done (use try-with-resources).
     */
    public Permit acquire(String username) {
        AtomicInteger counter = inFlight.computeIfAbsent(username, key -> new AtomicInteger());
        if (counter.incrementAndGet() > maxInFlight) {
            counter.decrementAndGet();
            throw new TooManyQuestionsException(maxInFlight);
        }
        return counter::decrementAndGet;
    }

    @FunctionalInterface
    public interface Permit extends AutoCloseable {

        @Override
        void close();
    }
}

package az.ingress.business.guardrail;

import az.ingress.core.exception.SpeechBusyException;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One customer can have only one recording being transcribed at a time.
 * In-memory: correct for a single instance, like {@link InFlightQuestionLimiter}.
 */
@Component
public class InFlightTranscriptionLimiter {

    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

    /**
     * Reserves the customer's only slot; close the returned permit when done (use try-with-resources).
     */
    public Permit acquire(String customerId) {
        if (!inFlight.add(customerId)) {
            throw new SpeechBusyException();
        }
        return () -> inFlight.remove(customerId);
    }

    @FunctionalInterface
    public interface Permit extends AutoCloseable {

        @Override
        void close();
    }
}

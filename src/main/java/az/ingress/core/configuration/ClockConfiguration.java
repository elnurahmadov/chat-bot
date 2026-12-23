package az.ingress.core.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfiguration {

    /**
     * Time source of the conversation time rules; replaceable in tests.
     */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}

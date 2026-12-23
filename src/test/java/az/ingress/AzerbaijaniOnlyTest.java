package az.ingress;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;

/**
 * The system speaks only Azerbaijani: no messages and no prompt examples in Russian or English.
 */
class AzerbaijaniOnlyTest {

    @Test
    void onlyTheAzerbaijaniMessagesExist() {
        assertThat(new ClassPathResource("messages_az.properties").exists()).isTrue();
        assertThat(new ClassPathResource("messages.properties").exists()).isFalse();
        assertThat(new ClassPathResource("messages_ru.properties").exists()).isFalse();
        assertThat(new ClassPathResource("messages_en.properties").exists()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"prompts/system-prompt.st", "prompts/user-prompt.st", "prompts/classify-question-system.st",
        "prompts/classify-question-user.st", "messages_az.properties"})
    void promptsAndMessagesContainNoRussianText(String path) throws IOException {
        assertThat(new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8)).doesNotContainPattern("\\p{IsCyrillic}");
    }
}

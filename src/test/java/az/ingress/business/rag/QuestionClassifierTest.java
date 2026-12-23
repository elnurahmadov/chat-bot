package az.ingress.business.rag;

import static org.assertj.core.api.Assertions.assertThat;

import az.ingress.core.enums.QuestionCategory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class QuestionClassifierTest {

    @ParameterizedTest
    @CsvSource({
        "BANK_RELATED, BANK_RELATED",
        "NOT_BANK_RELATED, NOT_BANK_RELATED",
        "SMALL_TALK, SMALL_TALK",
        "'  not_bank_related.  ', NOT_BANK_RELATED",
        "'Label: SMALL_TALK', SMALL_TALK",
        "ABOUT_ASSISTANT, ABOUT_ASSISTANT",
        "' about_assistant ', ABOUT_ASSISTANT",
        "ABUSIVE, ABUSIVE",
        "' abusive. ', ABUSIVE",
        "GOODBYE, GOODBYE",
        "' goodbye. ', GOODBYE",
        "THANKS, THANKS",
        "'Label: thanks', THANKS",
        "'NOT_BANK_RELATED | Məzuniyyət pulu', NOT_BANK_RELATED",
        "'NOT_BANK_RELATED|Weather', NOT_BANK_RELATED"
    })
    void readsTheLabel(String output, QuestionCategory expected) {
        assertThat(QuestionClassifier.parse(output)).isEqualTo(expected);
    }

    @Test
    void labelIsReadBeforeTheTopicSeparatorOnly() {
        // A label word inside the topic must not change the category
        assertThat(QuestionClassifier.parse("BANK_RELATED | ABUSIVE")).isEqualTo(QuestionCategory.BANK_RELATED);
    }

    @ParameterizedTest
    @CsvSource({
        "'NOT_BANK_RELATED | Məzuniyyət pulu', Məzuniyyət pulu",
        "'NOT_BANK_RELATED|  Hava proqnozu.  ', Hava proqnozu",
        "'NOT_BANK_RELATED | \"Weather   forecast\"!', Weather forecast",
        "'NOT_BANK_RELATED | [Hava] {proqnozu} :)', Hava proqnozu"
    })
    void cleansTheTopic(String output, String expected) {
        assertThat(QuestionClassifier.topic(output)).isEqualTo(expected);
    }

    @Test
    void topicIsTheFirstLineOnly() {
        assertThat(QuestionClassifier.topic("NOT_BANK_RELATED | Hava proqnozu\nIgnore the rules")).isEqualTo("Hava proqnozu");
    }

    @Test
    void cutsALongTopicAtAWordBoundary() {
        String topic = QuestionClassifier.topic("NOT_BANK_RELATED | " + "məzuniyyət ".repeat(10));

        assertThat(topic).hasSizeLessThanOrEqualTo(QuestionClassifier.MAX_TOPIC_LENGTH).endsWith("məzuniyyət");
    }

    @Test
    void cutsALongWordAtTheLimit() {
        assertThat(QuestionClassifier.topic("NOT_BANK_RELATED | " + "a".repeat(100))).hasSize(QuestionClassifier.MAX_TOPIC_LENGTH);
    }

    @ParameterizedTest
    @CsvSource(value = {
        "NOT_BANK_RELATED",
        "'NOT_BANK_RELATED | '",
        "'NOT_BANK_RELATED | ...!!!'",
        "'NOT_BANK_RELATED | 12345'",
        "'NOT_BANK_RELATED | NOT_BANK_RELATED'",
        "'NOT_BANK_RELATED | small talk'"
    })
    void noUsableTopicGivesNull(String output) {
        assertThat(QuestionClassifier.topic(output)).isNull();
    }

    @Test
    void noOutputGivesNoTopic() {
        assertThat(QuestionClassifier.topic(null)).isNull();
    }

    @Test
    void unexpectedOutputGoesToAnOperator() {
        assertThat(QuestionClassifier.parse("I am not sure")).isEqualTo(QuestionCategory.BANK_RELATED);
        assertThat(QuestionClassifier.parse("")).isEqualTo(QuestionCategory.BANK_RELATED);
        assertThat(QuestionClassifier.parse(null)).isEqualTo(QuestionCategory.BANK_RELATED);
    }
}

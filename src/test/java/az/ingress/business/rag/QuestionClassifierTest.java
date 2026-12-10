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
        "' about_assistant ', ABOUT_ASSISTANT"
    })
    void readsTheLabel(String output, QuestionCategory expected) {
        assertThat(QuestionClassifier.parse(output)).isEqualTo(expected);
    }

    @Test
    void unexpectedOutputGoesToAnOperator() {
        assertThat(QuestionClassifier.parse("I am not sure")).isEqualTo(QuestionCategory.BANK_RELATED);
        assertThat(QuestionClassifier.parse("")).isEqualTo(QuestionCategory.BANK_RELATED);
        assertThat(QuestionClassifier.parse(null)).isEqualTo(QuestionCategory.BANK_RELATED);
    }
}

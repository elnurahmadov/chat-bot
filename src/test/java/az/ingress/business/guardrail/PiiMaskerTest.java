package az.ingress.business.guardrail;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PiiMaskerTest {

    private final PiiMasker masker = new PiiMasker();

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Kartım 4111 1111 1111 1111 bloklanıb       | Kartım [CARD] bloklanıb
            card 4111-1111-1111-1111                   | card [CARD]
            IBAN AZ21NABZ00000000137010001944 nədir    | IBAN [IBAN] nədir
            Nömrəm +994 50 123 45 67                   | Nömrəm [PHONE]
            Nömrəm 050-123-45-67                       | Nömrəm [PHONE]
            Yaz: ali.v@bank.az                         | Yaz: [EMAIL]
            FIN 5ABCD12 olan müştəri                   | FIN [FIN] olan müştəri
            """)
    void masksPersonalData(String input, String expected) {
        assertThat(masker.mask(input)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Kredit kartı üzrə güzəşt müddəti neçə gündür?
            Hesab 1234567890123 üzrə komissiya
            Qayda № 2026/15 və maddə 3.2
            Tarif 1500 AZN, 12 ay
            """)
    void leavesOrdinaryTextUnchanged(String input) {
        assertThat(masker.mask(input)).isEqualTo(input);
    }

    @Test
    void handlesNullAndEmpty() {
        assertThat(masker.mask(null)).isNull();
        assertThat(masker.mask("")).isEmpty();
    }
}

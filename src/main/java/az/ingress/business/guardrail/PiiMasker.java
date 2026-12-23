package az.ingress.business.guardrail;

import org.springframework.stereotype.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.util.regex.Pattern.CASE_INSENSITIVE;

/**
 * Masks personal data in user input before it reaches the LLM, the logs or the database.
 * Heuristic, regex-based: card numbers (Luhn-checked), Azerbaijani IBANs, phone numbers, e-mails and FIN codes.
 */
@Component
public class PiiMasker {

    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
    private static final Pattern IBAN = Pattern.compile("\\bAZ\\d{2}\\s?[A-Z]{4}(\\s?[A-Z0-9]{4}){5}\\b", CASE_INSENSITIVE);
    private static final Pattern CARD = Pattern.compile("\\b\\d(?:[ -]?\\d){12,18}\\b");
    private static final Pattern PHONE = Pattern.compile(
        "(?<![\\w+])(?:\\+?994|0)[\\s-]?\\(?(?:10|12|50|51|55|60|70|77|99)\\)?[\\s-]?\\d{3}[\\s-]?\\d{2}[\\s-]?\\d{2}\\b");
    /**
     * FIN (personal identification code): 7 upper-case letters/digits with at least one of each.
     */
    private static final Pattern FIN = Pattern.compile("\\b(?=[A-Z0-9]{7}\\b)(?=[A-Z]*\\d)(?=\\d*[A-Z])[A-Z0-9]{7}\\b");

    private static String maskCards(String text) {
        Matcher matcher = CARD.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String digits = matcher.group().replaceAll("[ -]", "");
            String replacement = isLuhnValid(digits) ? "[CARD]" : matcher.group();
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static boolean isLuhnValid(String digits) {
        int sum = 0;
        boolean doubleIt = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (doubleIt) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
            doubleIt = !doubleIt;
        }
        return sum % 10 == 0;
    }

    public String mask(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String result = EMAIL.matcher(text).replaceAll("[EMAIL]");
        result = IBAN.matcher(result).replaceAll("[IBAN]");
        result = maskCards(result);
        result = PHONE.matcher(result).replaceAll("[PHONE]");
        return FIN.matcher(result).replaceAll("[FIN]");
    }
}

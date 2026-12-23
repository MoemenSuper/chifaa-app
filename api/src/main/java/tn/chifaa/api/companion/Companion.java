package tn.chifaa.api.companion;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import tn.chifaa.api.ContentController.Content;

/**
 * M5. Decides what to answer. No artificial intelligence: word lists and the approved library only.
 * The order matters: distress first, then medical limits, then the search.
 */
@Component
public class Companion {

    public enum Kind { DISTRESS, MEDICAL_LIMIT, ANSWER, NO_MATCH }

    /** trigger and severity are only set for DISTRESS, content and topic only for ANSWER. */
    public record Answer(Kind kind, String text, String language, String topic, Content content,
                         String trigger, String severity) {
    }

    public record Keyword(String trigger, String severity, List<String> phrases) {
    }

    private record KeywordFile(String status, List<Keyword> keywords) {
    }

    /** synonyms: a word people type -> the word used in the titles. */
    private record Rules(List<String> medicalLimits, Map<String, String> synonyms, Map<String, List<String>> topics,
                         Map<Kind, Map<String, String>> replies) {
    }

    private static final Set<String> COMMON_WORDS = Set.of("comment", "pourquoi", "quelle", "quelles", "quels", "avec",
            "pendant", "apres", "avant", "dans", "pour", "sans", "mieux", "faire", "vivre", "mon", "mes", "son", "ses",
            "كيف", "ماذا", "بعد", "قبل", "مع", "اثناء", "خلال");
    /** Which language to try next when no sheet exists in the wanted one. */
    private static final Map<String, List<String>> LANGUAGE_ORDER = Map.of(
            "French", List.of("French", "MSA", "Darija"),
            "MSA", List.of("MSA", "Darija", "French"),
            "Darija", List.of("Darija", "MSA", "French"));

    private final List<Keyword> distress;
    private final Rules rules;

    public Companion(ObjectMapper json) throws IOException {
        distress = read(json, "distress_keywords.json", KeywordFile.class).keywords().stream()
                .map(k -> new Keyword(k.trigger(), k.severity(), k.phrases().stream().map(Text::normalize).toList()))
                .toList();
        rules = read(json, "rules.json", Rules.class);
    }

    private static <T> T read(ObjectMapper json, String file, Class<T> type) throws IOException {
        try (InputStream in = Companion.class.getResourceAsStream("/companion/" + file)) {
            return json.readValue(in, type);
        }
    }

    /** @param preferredLanguage used when the message mixes languages */
    public Answer answer(String message, String preferredLanguage, List<Content> library) {
        String text = Text.normalize(message);
        String detected = Text.detectLanguage(message);
        String language = !detected.equals("Mixed") ? detected
                : LANGUAGE_ORDER.containsKey(preferredLanguage) ? preferredLanguage : "French";

        // The file lists the most serious words first, so the first match has the right severity.
        for (Keyword keyword : distress) {
            if (keyword.phrases().stream().anyMatch(p -> Text.contains(text, p))) {
                return new Answer(Kind.DISTRESS, reply(Kind.DISTRESS, language), language, null, null,
                        keyword.trigger(), keyword.severity());
            }
        }
        if (rules.medicalLimits().stream().anyMatch(p -> Text.contains(text, Text.normalize(p)))) {
            return new Answer(Kind.MEDICAL_LIMIT, reply(Kind.MEDICAL_LIMIT, language), language, null, null, null, null);
        }
        Content sheet = search(withSynonyms(text), language, library);
        if (sheet == null) {
            return new Answer(Kind.NO_MATCH, reply(Kind.NO_MATCH, language), language, null, null, null, null);
        }
        return new Answer(Kind.ANSWER, reply(Kind.ANSWER, language) + "\n\n" + sheet.contentText(), language,
                sheet.topic(), sheet, null, null);
    }

    private String withSynonyms(String text) {
        StringBuilder longer = new StringBuilder(text);
        rules.synonyms().forEach((typed, title) -> {
            if (Text.contains(text, Text.normalize(typed))) {
                longer.append(' ').append(Text.normalize(title));
            }
        });
        return longer.toString();
    }

    private Content search(String text, String language, List<Content> library) {
        for (String candidate : LANGUAGE_ORDER.get(language)) {
            Content best = library.stream().filter(c -> c.language().equals(candidate) && score(text, c) > 0)
                    .max(Comparator.comparingInt(c -> score(text, c))).orElse(null);
            if (best != null) {
                return best;
            }
        }
        return null;
    }

    /** A word of the title counts more than a word of the topic, so the most precise sheet wins. */
    private int score(String text, Content sheet) {
        List<String> titleWords = new ArrayList<>(List.of(Text.normalize(sheet.title()).split(" ")));
        // "the children" in a title must also be found by "my children", so the Arabic article is removed.
        titleWords.replaceAll(w -> w.startsWith("ال") && w.length() > 4 ? w.substring(2) : w);
        // Short French words are articles; Arabic words are often three letters long.
        titleWords.removeIf(w -> w.length() < (w.charAt(0) > 'ÿ' ? 3 : 4) || COMMON_WORDS.contains(w));
        int score = 3 * (int) titleWords.stream().filter(w -> Text.contains(text, w)).count();
        for (String word : rules.topics().getOrDefault(sheet.topic(), List.of())) {
            if (Text.contains(text, Text.normalize(word))) {
                score += 2;
            }
        }
        return score;
    }

    private String reply(Kind kind, String language) {
        return rules.replies().get(kind).get(language);
    }
}

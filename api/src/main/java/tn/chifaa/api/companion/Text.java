package tn.chifaa.api.companion;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/** Text helpers shared by the library search and the companion. */
public final class Text {
    /** Everyday Tunisian words that standard Arabic does not use. */
    private static final List<String> DARIJA = List.of("شنوه", "شنيه", "برشا", "نحب", "كيفاش", "باش", "موش", "قداش",
            "علاش", "توه", "توا", "ياسر", "فما", "فمه", "نجم", "وقتاش", "شكون", "متاع", "عندي", "هكه", "اكاهو", "ماعادش");
    private static final List<String> DARIJA_LATIN = List.of("chnowa", "chnoua", "chneya", "kifech", "kifeh", "barcha",
            "nheb", "n7eb", "mouch", "mech", "bech", "bch", "3andi", "9adech", "9adeh", "3lech", "alech", "tawa",
            "yesser", "famma", "fama", "najjem", "nejjem", "wa9tech", "chkoun", "mta3", "mte3", "rou7i", "7aja");

    /** Lower case, no accents, one form per Arabic letter, punctuation replaced by single spaces. */
    public static String normalize(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}|ـ", "")
                .replace("œ", "oe").replace('ة', 'ه').replace('ى', 'ي').replace('ٱ', 'ا')
                .replaceAll("([0-9])(mg|ml|g)\\b", "$1 $2")
                .replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /**
     * True when the phrase begins at the start of a word. The end is left free, so "suicid" finds "suicidaire".
     * In Arabic, "and" and "the" are glued to the next word, so they are accepted before the phrase.
     */
    public static boolean contains(String normalizedText, String normalizedPhrase) {
        String text = " " + normalizedText;
        return List.of(" ", " و", " ال", " وال", " ف", " ب").stream().anyMatch(p -> text.contains(p + normalizedPhrase));
    }

    /** Returns Darija, French, MSA or Mixed. A simple word list, not a language model. */
    public static String detectLanguage(String text) {
        String normalized = normalize(text);
        boolean arabic = normalized.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.ARABIC);
        boolean latin = normalized.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN);
        List<String> words = List.of(normalized.split(" "));
        if (arabic && latin) {
            return "Mixed";
        }
        if (arabic) {
            return words.stream().anyMatch(DARIJA::contains) ? "Darija" : "MSA";
        }
        // Tunisians write Arabic sounds with digits: 3 for ع, 7 for ح, 9 for ق, 5 for خ.
        boolean arabizi = words.stream().anyMatch(w -> DARIJA_LATIN.contains(w) || w.matches("[a-z]*[3579][a-z]{2,}|[a-z]{2,}[3579][a-z]*"));
        return arabizi ? "Darija" : "French";
    }

    private Text() {
    }
}

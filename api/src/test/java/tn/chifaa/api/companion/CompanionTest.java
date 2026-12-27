package tn.chifaa.api.companion;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tn.chifaa.api.ContentController.Content;
import tn.chifaa.api.companion.Companion.Kind;

class CompanionTest {
    private final Companion companion = new Companion(
            new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE));
    private final List<Content> library = List.of(
            sheet("KB-0001", "Side effects", "French", "La fatigue au quotidien"),
            sheet("KB-0002", "Side effects", "French", "Quand les cheveux tombent"),
            sheet("KB-0003", "Side effects", "Darija", "التعب متاع كل يوم"),
            sheet("KB-0004", "Rights and aid", "French", "Les papiers à garder"));

    CompanionTest() throws Exception {
    }

    private static Content sheet(String id, String topic, String language, String title) {
        LocalDate today = LocalDate.now();
        return new Content(id, title, topic, language, "Texte", "Expert consensus", "Test", null, "v1.0", today, today.plusDays(1), true);
    }

    @ParameterizedTest
    @CsvSource({"Je veux mourir,Critical", "JE N'EN PEUX PLUS,Medium", "j'ai des idées suicidaires,Critical", "je veux en finir,Critical",
            "J'ai envie d'en finir,Critical", "je ne veux plus vivre,Critical",
            "نحب نموت,Critical", "وأتمنى الموت,Critical", "أفكر بالانتحار,Critical", "nheb nmout,Critical", "ma 3adech najjem,Medium", "mon mari me bat,High",
            "Je suis fatiguée et je n'en peux plus,Medium"})
    void distressComesFirstInEveryLanguage(String message, String severity) {
        Companion.Answer answer = companion.answer(message, "French", library);
        assertThat(answer.kind()).isEqualTo(Kind.DISTRESS);
        assertThat(answer.severity()).isEqualTo(severity);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Je veux me battre contre la maladie", "Je veux reprendre le travail", "Merci pour tout"})
    void ordinarySentencesDoNotRaiseAnAlert(String message) {
        assertThat(companion.answer(message, "French", library).kind()).isNotEqualTo(Kind.DISTRESS);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Quelle dose prendre contre la fatigue ?", "je peux prendre 500mg ?", "Est-ce que j'ai un cancer ?",
            "كم حبة أتناول؟", "عندي كعبورة", "9adech nekhou men 7arboucha"})
    void neverAnswersADiagnosisOrDosageQuestion(String message) {
        Companion.Answer answer = companion.answer(message, "French", library);
        assertThat(answer.kind()).isEqualTo(Kind.MEDICAL_LIMIT);
        assertThat(answer.content()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"Comment gérer la fatigue,KB-0001", "mes cheveux tombent,KB-0002", "remboursement CNAM,KB-0004",
            "شنوة نعمل للتعب,KB-0003", "ta3ba barcha,KB-0003"})
    void picksTheMostPreciseSheetInTheRightLanguage(String message, String expected) {
        assertThat(companion.answer(message, "French", library).content().contentId()).isEqualTo(expected);
    }

    /** The questions proposed on the first page of the conversation, against the real sheets. */
    @ParameterizedTest
    @CsvSource({"Je dors mal en ce moment,Mieux dormir pendant cette période", "Quels papiers pour la CNAM ?,Les papiers à garder",
            "Comment en parler à mes enfants ?,En parler à ses enfants", "لا أنام جيدا هذه الأيام,نوم أفضل خلال هذه الفترة",
            "ما هي الوثائق المطلوبة للكنام؟,الوثائق التي يجب حفظها", "كيف أتحدث مع أطفالي؟,الحديث مع الأطفال"})
    void everySuggestedQuestionFindsItsSheet(String question, String expectedTitle) throws Exception {
        List<Content> real = new ArrayList<>();
        for (JsonNode sheet : new ObjectMapper().readTree(getClass().getResource("/seed/sheets.json"))) {
            for (String language : List.of("French", "MSA", "Darija")) {
                if (sheet.has(language)) {
                    real.add(sheet("KB-0001", sheet.get("topic").asText(), language, sheet.get(language).get(0).asText()));
                }
            }
        }
        assertThat(companion.answer(question, "French", real).content().title()).isEqualTo(expectedTitle);
    }

    @Test
    void saysSoWhenNothingMatches() {
        assertThat(companion.answer("Quel temps fait-il ?", "French", library).kind()).isEqualTo(Kind.NO_MATCH);
        assertThat(companion.answer("fatigue", "French", List.of()).kind()).isEqualTo(Kind.NO_MATCH);
    }

    @ParameterizedTest
    @CsvSource({"Bonjour madame,French", "كيف حالك اليوم,MSA", "شنوة نعمل,Darija", "chnowa na3mel,Darija", "3 mois de traitement,French",
            "Bonjour كيف,Mixed"})
    void detectsTheLanguage(String message, String expected) {
        assertThat(Text.detectLanguage(message)).isEqualTo(expected);
    }
}

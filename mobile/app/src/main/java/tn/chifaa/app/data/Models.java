package tn.chifaa.app.data;

import java.util.ArrayList;
import java.util.List;

/** What the API sends and receives. Field names become snake_case in JSON (see {@link ApiClient}). */
public final class Models {

    public static class Phone {
        public String phone;
        public String code;

        public Phone(String phone, String code) {
            this.phone = phone;
            this.code = code;
        }
    }

    public static class CodeSent {
        public String code;
    }

    /** token for a known number, signupToken for a new one. */
    public static class Verified {
        public String token;
        public String signupToken;
    }

    public static class Registration {
        public String signupToken;
        public boolean ageConfirmed;
        public String ageBand;
        public String governorate;
        public String preferredLanguage;
        public String displayName;
        public String consentVersion = ApiClient.CONSENT_VERSION;
        public boolean serviceConsent;
        public boolean healthConsent;
        public boolean surveyConsent;
    }

    public static class Profile {
        public String displayName;
        public String ageBand;
        public String governorate;
        public String preferredLanguage;
        public List<String> consents = new ArrayList<>();

        public boolean allows(String purpose) {
            return consents.contains(purpose);
        }
    }

    public static class ProfileUpdate {
        public String displayName;
        public String ageBand;
        public String governorate;
        public String preferredLanguage;
    }

    public static class Consent {
        public String consentId;
        public String consentPurpose;
        public String consentVersion;
        public String consentStatus;
        public String givenAt;
    }

    public static class ConsentGiven {
        public String consentPurpose;
        public String consentVersion = ApiClient.CONSENT_VERSION;

        public ConsentGiven(String purpose) {
            consentPurpose = purpose;
        }
    }

    public static class DataRequest {
        public String requestId;
        public String recordType;
        public String receivedAt;
        public String closedAt;
    }

    public static class NewRequest {
        public String recordType;

        public NewRequest(String type) {
            recordType = type;
        }
    }

    /** null means she prefers not to answer. */
    public static class HealthProfile {
        public String cancerType;
        public String carePhase;
        public String diagnosisPeriodBand;
        public Integer diagnosisYear;
        public String facilityType;
        public Boolean fertilityInfoInterest;
        public List<String> treatmentTypes = new ArrayList<>();
    }

    public static class Checkin {
        public String checkinDate;
        public List<String> sideEffects = new ArrayList<>();
    }

    public static class SheetSummary {
        public String contentId;
        public String title;
        public String topic;
        public String language;
        public boolean isFictional;

        /** The number that chooses the colours of its tiles: always the same for the same sheet. */
        public int look() {
            return contentId.hashCode();
        }
    }

    public static class Sheet extends SheetSummary {
        public String contentText;
        public String sourceReference;
        public String evidenceLevel;
        public String contentVersion;
        public String reviewDate;
        public String expiryDate;
    }

    public static class Organisation {
        public String orgId;
        public String orgName;
        public String serviceType;
        public String governorate;
        public String contactPhone;
        public String address;
        public String cost;
        public String verifiedDate;
        public List<String> serviceLanguages = new ArrayList<>();
    }

    public static class HelpResource {
        public String nameFr;
        public String nameAr;
        public String detailFr;
        public String detailAr;
        public String phone;
    }

    public static class Question {
        public String sessionId;
        public String text;

        public Question(String sessionId, String text) {
            this.sessionId = sessionId;
            this.text = text;
        }
    }

    public static class Message {
        public String messageId;
        public String senderRole;
        public String messageText;
        public boolean distressFlag;
        public String contentId;
        public String topicTag;
        public Integer userFeedback;

        /** Filled in by the app for the display. */
        public transient String kind;
        public transient String contentTitle;

        public boolean fromUser() {
            return "User".equals(senderRole);
        }
    }

    public static class Exchange {
        public String sessionId;
        public Message question;
        public Message reply;
        public String kind;
        public String contentTitle;
    }

    public static class ChatSession {
        public String sessionId;
        public String startedAt;
        public String firstMessage;
    }

    public static class Rating {
        public int rating;

        public Rating(int rating) {
            this.rating = rating;
        }
    }

    public static class GameModule {
        public String moduleId;
        public String title;
        public String lesson;
        public int attempts;
        public Integer bestScore;
        public List<GameQuestion> questions = new ArrayList<>();
    }

    public static class GameQuestion {
        public String text;
        public List<String> choices = new ArrayList<>();
    }

    public static class Answers {
        public List<Integer> choices;

        public Answers(List<Integer> choices) {
            this.choices = choices;
        }
    }

    public static class GameStarted {
        public String attemptId;
        public int preScore;
    }

    public static class GameResult {
        public int preScore;
        public int quizScore;
        public List<Correction> corrections = new ArrayList<>();
    }

    public static class Correction {
        public String question;
        public String chosen;
        public String correct;
        public boolean right;
        public String explanation;
    }

    public static class SurveyState {
        public boolean answered;
    }

    public static class Survey {
        public List<String> unmetNeeds;
        public List<String> supportSources;
        public int chifaaSatisfaction;
        public String openComments;
    }

    public static class ErrorBody {
        public String error;
    }

    private Models() {
    }
}

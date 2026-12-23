-- CHIFAA database: 16 main tables + 5 association tables, 25 foreign keys.
-- Follows section 5.1 of docs/spec/cahier-des-charges-v2.pdf.
--
-- PROVISIONAL lists: the spec gives the number of values but not the values for
-- AT-007 (care phase), AT-022 (trigger type), AT-044 (source type), AT-073 (side
-- effects). They must be replaced by those of the v0.5 catalogue once we have it.

CREATE DOMAIN governorate_code AS CHAR(5) CHECK (VALUE IN (
    'TN-11','TN-12','TN-13','TN-14','TN-21','TN-22','TN-23','TN-31','TN-32','TN-33','TN-34','TN-41',
    'TN-42','TN-43','TN-51','TN-52','TN-53','TN-61','TN-71','TN-72','TN-73','TN-81','TN-82','TN-83'));

-- Readable identifiers (CS-00001, KB-0001...) come from sequences.
CREATE SEQUENCE consent_seq;
CREATE SEQUENCE kb_seq;
CREATE SEQUENCE org_seq;
CREATE SEQUENCE request_seq;

---------------------------------------------------------------- team reference

CREATE TABLE staff (
    staff_id      VARCHAR(10)  PRIMARY KEY CHECK (staff_id ~ '^[A-Z]{2}-[0-9]{2}$'),
    login         VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role          VARCHAR(20)  NOT NULL CHECK (role IN
                    ('Data steward','Clinical reviewer','Safety reviewer','Content team','Admin')),
    mfa_enabled   BOOLEAN      NOT NULL DEFAULT TRUE,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE kb_items (
    content_id          VARCHAR(7)   PRIMARY KEY DEFAULT 'KB-' || lpad(nextval('kb_seq')::text, 4, '0')
                                     CHECK (content_id ~ '^KB-[0-9]{4}$'),
    clinical_reviewer   VARCHAR(10)  REFERENCES staff (staff_id) ON DELETE RESTRICT,
    superseded_by       VARCHAR(7)   REFERENCES kb_items (content_id) ON DELETE SET NULL,
    title               VARCHAR(200) NOT NULL,
    topic               VARCHAR(50)  NOT NULL,
    content_text        TEXT         NOT NULL,
    language            VARCHAR(10)  NOT NULL CHECK (language IN ('Darija','French','MSA')),
    source_type         VARCHAR(25)  NOT NULL CHECK (source_type IN  -- PROVISIONAL (AT-044)
                          ('Clinical guideline','Peer-reviewed article','Institutional website',
                           'Expert consensus','Patient association')),
    source_reference    TEXT         NOT NULL,
    evidence_level      VARCHAR(20)  CHECK (evidence_level IN ('High','Moderate','Low','Expert opinion')),
    local_applicability VARCHAR(20)  CHECK (local_applicability IN ('Applies','Needs adaptation','Not applicable')),
    content_version     VARCHAR(10)  NOT NULL CHECK (content_version ~ '^v[0-9]+\.[0-9]+$'),
    approval_status     VARCHAR(20)  NOT NULL DEFAULT 'Draft'
                                     CHECK (approval_status IN ('Draft','Clinically approved','Retired')),
    review_date         DATE,
    expiry_date         DATE,
    is_fictional        BOOLEAN      NOT NULL DEFAULT TRUE,
    CHECK (expiry_date > review_date),
    CHECK (superseded_by <> content_id),
    CHECK (approval_status <> 'Clinically approved'
           OR (review_date IS NOT NULL AND expiry_date IS NOT NULL AND clinical_reviewer IS NOT NULL))
);

-- What the app may show. Library, search and companion all read this view, so the rule is written once.
CREATE VIEW visible_kb_items AS
    SELECT * FROM kb_items WHERE approval_status = 'Clinically approved' AND expiry_date >= CURRENT_DATE;

CREATE TABLE organisations (
    org_id              VARCHAR(7)   PRIMARY KEY DEFAULT 'ORG-' || lpad(nextval('org_seq')::text, 3, '0')
                                     CHECK (org_id ~ '^ORG-[0-9]{3}$'),
    org_name            VARCHAR(200) NOT NULL,
    service_type        VARCHAR(30)  NOT NULL CHECK (service_type IN
                          ('Oncology','Psychological','Legal','Fertility','Financial','Peer support',
                           'Prosthesis and wigs','Transport','CNAM assistance')),
    governorate         governorate_code NOT NULL,
    contact_phone       VARCHAR(20),
    address             TEXT,
    cost                VARCHAR(20)  CHECK (cost IN ('Free','Covered by CNAM','Paid','Unknown')),
    verified_date       DATE         NOT NULL,
    verification_method VARCHAR(25)  CHECK (verification_method IN ('Phone call','Site visit','Partner confirmation'))
);

CREATE TABLE organisation_languages (
    org_id   VARCHAR(7)  NOT NULL REFERENCES organisations (org_id) ON DELETE CASCADE,
    language VARCHAR(10) NOT NULL CHECK (language IN ('Darija','French','MSA')),
    PRIMARY KEY (org_id, language)
);

CREATE TABLE game_modules (
    module_id VARCHAR(5)   PRIMARY KEY CHECK (module_id ~ '^GM-[0-9]{2}$'),
    title     VARCHAR(200) NOT NULL,
    topic     VARCHAR(50)  NOT NULL,
    active    BOOLEAN      NOT NULL DEFAULT TRUE
);

---------------------------------------------------------- profile and identity

CREATE TABLE users (
    user_pid           UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    age_band           VARCHAR(10) NOT NULL CHECK (age_band IN ('18–29','30–39','40–49','50–59','60+')),
    governorate        governorate_code NOT NULL,
    preferred_language VARCHAR(10) NOT NULL CHECK (preferred_language IN ('Darija','French','MSA','Mixed')),
    access_channel     VARCHAR(10) CHECK (access_channel IN ('App','Web','WhatsApp','Voice')),
    age_confirmed_18plus BOOLEAN   NOT NULL CHECK (age_confirmed_18plus = TRUE),
    registration_date  DATE        NOT NULL DEFAULT CURRENT_DATE,
    last_active_date   DATE        CHECK (last_active_date >= registration_date)
);

-- The only table that knows who the person is. Phone and name are encrypted by the API.
CREATE TABLE identities (
    identity_record_id UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_pid           UUID        NOT NULL UNIQUE REFERENCES users (user_pid) ON DELETE CASCADE,
    phone_number_enc   BYTEA       NOT NULL,
    phone_hash         CHAR(64)    NOT NULL UNIQUE,
    display_name_enc   BYTEA,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- SET NULL: the consent stays as proof after the account is deleted.
CREATE TABLE consents (
    consent_id      VARCHAR(8)  PRIMARY KEY DEFAULT 'CS-' || lpad(nextval('consent_seq')::text, 5, '0')
                                CHECK (consent_id ~ '^CS-[0-9]{5}$'),
    user_pid        UUID        REFERENCES users (user_pid) ON DELETE SET NULL,
    consent_purpose VARCHAR(25) NOT NULL CHECK (consent_purpose IN
                      ('Service use','Health data','AI training reuse','Research interview',
                       'Survey','Usability test','Recording')),
    consent_version VARCHAR(10) NOT NULL CHECK (consent_version ~ '^v[0-9]+\.[0-9]+$'),
    consent_status  VARCHAR(10) NOT NULL CHECK (consent_status IN ('Given','Withdrawn','Expired')),
    given_at        TIMESTAMPTZ NOT NULL,
    withdrawn_at    TIMESTAMPTZ CHECK (withdrawn_at >= given_at),
    capture_method  VARCHAR(20) NOT NULL CHECK (capture_method IN ('In-app','Written form','Recorded verbal')),
    CHECK ((consent_status = 'Withdrawn') = (withdrawn_at IS NOT NULL))
);
-- At most one active consent per person and purpose.
CREATE UNIQUE INDEX one_active_consent ON consents (user_pid, consent_purpose) WHERE consent_status = 'Given';

------------------------------------------------------------------- health data

-- NULL in an optional field means "prefer not to say".
CREATE TABLE health_profiles (
    user_pid               UUID        PRIMARY KEY REFERENCES users (user_pid) ON DELETE CASCADE,
    cancer_type            VARCHAR(25) CHECK (cancer_type IN ('Breast','Cervical','Other','Prefer not to say')),
    care_phase             VARCHAR(30) CHECK (care_phase IN  -- PROVISIONAL (AT-007)
                             ('Newly diagnosed','Awaiting treatment','In active treatment',
                              'Post-treatment follow-up','Remission','Recurrence','Prefer not to say')),
    diagnosis_period_band  VARCHAR(10) CHECK (diagnosis_period_band IN ('<1 yr','1–2 yrs','3–5 yrs','>5 yrs')),
    diagnosis_year         SMALLINT    CHECK (diagnosis_year BETWEEN 1950 AND EXTRACT(YEAR FROM CURRENT_DATE)),
    facility_type          VARCHAR(20) CHECK (facility_type IN
                             ('Public hospital','Private clinic','Abroad','Prefer not to say')),
    fertility_info_interest BOOLEAN,
    health_consent_version VARCHAR(10) NOT NULL,
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE health_profile_treatments (
    user_pid       UUID        NOT NULL REFERENCES health_profiles (user_pid) ON DELETE CASCADE,
    treatment_type VARCHAR(20) NOT NULL CHECK (treatment_type IN
                     ('Surgery','Reconstruction','Chemotherapy','Radiotherapy','Hormone therapy',
                      'Targeted therapy','Immunotherapy','Prefer not to say')),
    PRIMARY KEY (user_pid, treatment_type)
);

CREATE TABLE health_checkins (
    checkin_id   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_pid     UUID NOT NULL REFERENCES users (user_pid) ON DELETE CASCADE,
    checkin_date DATE NOT NULL
);

CREATE TABLE checkin_side_effects (
    checkin_id  UUID        NOT NULL REFERENCES health_checkins (checkin_id) ON DELETE CASCADE,
    side_effect VARCHAR(25) NOT NULL CHECK (side_effect IN  -- PROVISIONAL (AT-073)
                  ('Fatigue','Nausea','Hair loss','Pain','Arm swelling','Hot flushes','Skin changes',
                   'Sleep problems','Low mood','Tingling','Other')),
    PRIMARY KEY (checkin_id, side_effect)
);

------------------------------------------------------- conversation and safety

CREATE TABLE chat_sessions (
    session_id UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_pid   UUID        NOT NULL REFERENCES users (user_pid) ON DELETE CASCADE,
    channel    VARCHAR(10) NOT NULL CHECK (channel IN ('App','Web','WhatsApp','Voice')),
    started_at TIMESTAMPTZ NOT NULL,
    ended_at   TIMESTAMPTZ CHECK (ended_at >= started_at)
);

CREATE TABLE messages (
    message_id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id          UUID        NOT NULL REFERENCES chat_sessions (session_id) ON DELETE CASCADE,
    content_id          VARCHAR(7)  REFERENCES kb_items (content_id) ON DELETE SET NULL,
    sender_role         VARCHAR(15) NOT NULL CHECK (sender_role IN ('User','AI','Human reviewer')),
    message_timestamp   TIMESTAMPTZ NOT NULL,
    message_text        TEXT        NOT NULL,
    detected_language   VARCHAR(10) CHECK (detected_language IN ('Darija','French','MSA','Mixed')),
    topic_tag           VARCHAR(50),
    distress_flag       BOOLEAN     NOT NULL DEFAULT FALSE,
    rephrase_flag       BOOLEAN     NOT NULL DEFAULT FALSE,
    error_flag          BOOLEAN     NOT NULL DEFAULT FALSE,
    response_latency_ms INTEGER     CHECK (response_latency_ms >= 0),
    kb_version          VARCHAR(12) CHECK (kb_version ~ '^KB-[0-9]{8}$'),
    user_feedback       SMALLINT    CHECK (user_feedback BETWEEN 1 AND 5)
);

-- SET NULL on the person and the conversation: the alert is kept for audit.
CREATE TABLE safety_events (
    event_id         UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_pid         UUID        REFERENCES users (user_pid) ON DELETE SET NULL,
    session_id       UUID        REFERENCES chat_sessions (session_id) ON DELETE SET NULL,
    reviewer_id      VARCHAR(10) REFERENCES staff (staff_id) ON DELETE RESTRICT,
    org_id           VARCHAR(7)  REFERENCES organisations (org_id) ON DELETE SET NULL,
    trigger_type     VARCHAR(30) NOT NULL CHECK (trigger_type IN  -- PROVISIONAL (AT-022)
                       ('Distress keyword','Self-harm keyword','Violence keyword','Emergency keyword',
                        'Repeated distress','User request','Staff report')),
    severity         VARCHAR(10) NOT NULL CHECK (severity IN ('Low','Medium','High','Critical')),
    action_taken     VARCHAR(20) CHECK (action_taken IN ('Resource shared','Human contacted','Referral','None needed')),
    event_status     VARCHAR(12) NOT NULL DEFAULT 'Open'
                                 CHECK (event_status IN ('Open','In progress','Resolved','Closed')),
    flagged_at       TIMESTAMPTZ NOT NULL,
    resolved_at      TIMESTAMPTZ CHECK (resolved_at >= flagged_at),
    referral_outcome VARCHAR(10) CHECK (referral_outcome IN ('Contacted','Attended','Declined','Unknown','N/A'))
);

--------------------------------------------------------- activity and requests

CREATE TABLE game_attempts (
    attempt_id        UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_pid          UUID        NOT NULL REFERENCES users (user_pid) ON DELETE CASCADE,
    module_id         VARCHAR(5)  NOT NULL REFERENCES game_modules (module_id) ON DELETE RESTRICT,
    attempt_number    SMALLINT    NOT NULL CHECK (attempt_number >= 1),
    pre_score         SMALLINT    CHECK (pre_score BETWEEN 0 AND 100),
    quiz_score        SMALLINT    CHECK (quiz_score BETWEEN 0 AND 100),
    completion_status VARCHAR(10) NOT NULL CHECK (completion_status IN ('Started','Completed')),
    completed_at      TIMESTAMPTZ,
    UNIQUE (user_pid, module_id, attempt_number),
    CHECK (completion_status <> 'Completed' OR completed_at IS NOT NULL)
);

CREATE TABLE survey_responses (
    response_id               UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    user_pid                  UUID         NOT NULL REFERENCES users (user_pid) ON DELETE CASCADE,
    consent_id                VARCHAR(8)   NOT NULL REFERENCES consents (consent_id) ON DELETE RESTRICT,
    survey_wave               VARCHAR(5)   NOT NULL CHECK (survey_wave ~ '^W[0-9]+$'),
    survey_date               DATE         NOT NULL,
    time_since_diagnosis_band VARCHAR(10)  CHECK (time_since_diagnosis_band IN ('<1 yr','1–2 yrs','3–5 yrs','>5 yrs')),
    quality_of_life_score     NUMERIC(5,2),
    chifaa_satisfaction       SMALLINT     CHECK (chifaa_satisfaction BETWEEN 1 AND 5),
    open_comments             TEXT
);

CREATE TABLE survey_unmet_needs (
    response_id UUID        NOT NULL REFERENCES survey_responses (response_id) ON DELETE CASCADE,
    need        VARCHAR(15) NOT NULL CHECK (need IN
                  ('Information','Emotional','Financial','Legal','Fertility','Practical','Other')),
    PRIMARY KEY (response_id, need)
);

CREATE TABLE survey_support_sources (
    response_id UUID        NOT NULL REFERENCES survey_responses (response_id) ON DELETE CASCADE,
    source      VARCHAR(15) NOT NULL CHECK (source IN
                  ('Family','Peers','Association','Clinician','Online','CHIFAA')),
    PRIMARY KEY (response_id, source)
);

CREATE TABLE data_requests (
    request_id     VARCHAR(7)  PRIMARY KEY DEFAULT 'REQ-' || lpad(nextval('request_seq')::text, 3, '0')
                               CHECK (request_id ~ '^REQ-[0-9]{3}$'),
    user_pid       UUID        REFERENCES users (user_pid) ON DELETE SET NULL,
    handled_by     VARCHAR(10) REFERENCES staff (staff_id) ON DELETE RESTRICT,
    record_type    VARCHAR(25) NOT NULL CHECK (record_type IN
                     ('Access request','Rectification','Deletion request','Consent withdrawal','Incident / breach')),
    received_at    DATE        NOT NULL,
    closed_at      DATE        CHECK (closed_at >= received_at),
    outcome        TEXT,
    inpdp_notified BOOLEAN     NOT NULL DEFAULT FALSE
);

CREATE TABLE access_log (
    log_id      UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    staff_id    VARCHAR(10) NOT NULL REFERENCES staff (staff_id) ON DELETE RESTRICT,
    table_name  VARCHAR(50) NOT NULL,
    record_ref  VARCHAR(50) NOT NULL,
    action      VARCHAR(10) NOT NULL CHECK (action IN ('Read','Export','Edit','Delete')),
    purpose     VARCHAR(20) NOT NULL CHECK (purpose IN
                  ('Safety follow-up','Support','Analysis','Maintenance','Audit','Other')),
    accessed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Append-only: the database itself refuses to rewrite the access log.
CREATE FUNCTION refuse_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% is append-only', TG_TABLE_NAME;
END $$;
CREATE TRIGGER access_log_append_only BEFORE UPDATE OR DELETE OR TRUNCATE ON access_log
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_change();

---------------------------------------------------------------------- indexes
-- PostgreSQL does not index foreign keys by itself.
CREATE INDEX ON health_checkins (user_pid, checkin_date);
CREATE INDEX ON chat_sessions (user_pid, started_at);
CREATE INDEX ON messages (session_id, message_timestamp);
CREATE INDEX ON safety_events (event_status, flagged_at);
CREATE INDEX ON survey_responses (user_pid);
CREATE INDEX ON data_requests (user_pid);
CREATE INDEX ON access_log (accessed_at);
CREATE INDEX ON kb_items (approval_status, language, topic);
CREATE INDEX ON organisations (governorate, service_type);

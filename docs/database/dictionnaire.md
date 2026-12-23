# Dictionnaire de données

21 tables : les 16 du cahier des charges et 5 tables d'association pour les attributs à plusieurs valeurs ([ADR 0005](../adr/0005-association-tables.md)). Le schéma exact est dans [db/schema.sql](../../db/schema.sql). Un test vérifie qu'aucune colonne ne manque ici.

- **Oblig.** : la valeur est obligatoire. Dans une table facultative, vide veut dire « non précisé ».
- **Clé** : PK = clé primaire, FK = clé étrangère, U = valeur unique.
- **Provisoire** : le cahier des charges donne le nombre de valeurs, mais pas les valeurs. Elles seront remplacées par celles du catalogue v0.5.

## staff

Comptes de l'équipe. Un compte est désactivé, jamais supprimé.

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `staff_id` | VARCHAR(10) | oui | PK | Numéro de la personne, deux lettres et deux chiffres (`CR-01`). |
| `login` | VARCHAR(100) | oui | U | Identifiant de connexion. |
| `password_hash` | VARCHAR(255) | oui |  | Empreinte BCrypt du mot de passe. Le mot de passe n'est jamais enregistré. |
| `role` | VARCHAR(20) | oui |  | `Data steward`, `Clinical reviewer`, `Safety reviewer`, `Content team` ou `Admin`. Décide des pages visibles. |
| `mfa_enabled` | BOOLEAN | oui |  | Deuxième étape de connexion demandée. |
| `active` | BOOLEAN | oui |  | Faux : la connexion est refusée. |
| `created_at` | TIMESTAMPTZ | oui |  | Création du compte. |

## kb_items

Fiches de la bibliothèque. Seules les fiches validées et non expirées sont lues par l'application, à travers la vue `visible_kb_items`.

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `content_id` | VARCHAR(7) | oui | PK | Numéro de la fiche (`KB-0001`). |
| `clinical_reviewer` | VARCHAR(10) |  | FK → `staff` (RESTRICT) | Qui a validé la fiche. |
| `superseded_by` | VARCHAR(7) |  | FK → `kb_items` (SET NULL) | Nouvelle version qui remplace celle-ci. |
| `title` | VARCHAR(200) | oui |  | Titre affiché. |
| `topic` | VARCHAR(50) | oui |  | Sujet. **Provisoire** : la liste officielle des sujets n'est pas encore connue (Q-08). |
| `content_text` | TEXT | oui |  | Texte de la fiche. |
| `language` | VARCHAR(10) | oui |  | `Darija`, `French` ou `MSA`. |
| `source_type` | VARCHAR(25) | oui |  | Type de source. **Provisoire** (AT-044). |
| `source_reference` | TEXT | oui |  | D'où vient l'information. |
| `evidence_level` | VARCHAR(20) |  |  | Niveau de preuve : `High`, `Moderate`, `Low`, `Expert opinion`. Obligatoire à la validation. |
| `local_applicability` | VARCHAR(20) |  |  | `Applies`, `Needs adaptation` ou `Not applicable` en Tunisie. |
| `content_version` | VARCHAR(10) | oui |  | Version (`v1.0`). |
| `approval_status` | VARCHAR(20) | oui |  | `Draft`, `Clinically approved` ou `Retired`. |
| `review_date` | DATE |  |  | Date de la validation. |
| `expiry_date` | DATE |  |  | Après cette date, la fiche disparaît de l'application. Postérieure à `review_date`. |
| `is_fictional` | BOOLEAN | oui |  | Vrai pour toutes les fiches du projet : affiche « Contenu fictif – non validé ». |

## organisations

Annuaire des services.

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `org_id` | VARCHAR(7) | oui | PK | Numéro du service (`ORG-001`). |
| `org_name` | VARCHAR(200) | oui |  | Nom. |
| `service_type` | VARCHAR(30) | oui |  | Un des 9 types de service (oncologie, soutien psychologique, aide juridique…). |
| `governorate` | CHAR(5) | oui |  | Code ISO d'un des 24 gouvernorats (`TN-11`). |
| `contact_phone` | VARCHAR(20) |  |  | Téléphone. |
| `address` | TEXT |  |  | Adresse. |
| `cost` | VARCHAR(20) |  |  | `Free`, `Covered by CNAM`, `Paid` ou `Unknown`. |
| `verified_date` | DATE | oui |  | Dernière vérification. Au-delà de 12 mois, le service remonte en tête de liste dans l'espace équipe. |
| `verification_method` | VARCHAR(25) |  |  | `Phone call`, `Site visit` ou `Partner confirmation`. |

## organisation_languages

Langues parlées par un service (attribut multivalué, voir ADR 0005).

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `org_id` | VARCHAR(7) | oui | PK, FK → `organisations` (CASCADE) | Service. |
| `language` | VARCHAR(10) | oui | PK | `Darija`, `French` ou `MSA`. |

## game_modules

Quiz éducatifs. Les questions sont dans `api/src/main/resources/game/questions.json`.

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `module_id` | VARCHAR(5) | oui | PK | Numéro du quiz (`GM-01`). |
| `title` | VARCHAR(200) | oui |  | Titre. |
| `topic` | VARCHAR(50) | oui |  | Sujet. |
| `active` | BOOLEAN | oui |  | Faux : le quiz n'est plus proposé. |

## users

Profil sans nom. Partout ailleurs, la personne n'est connue que par `user_pid`.

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `user_pid` | UUID | oui | PK | Pseudonyme tiré au hasard. |
| `age_band` | VARCHAR(10) | oui |  | Tranche d'âge, jamais la date de naissance. |
| `governorate` | CHAR(5) | oui |  | Gouvernorat (code ISO). |
| `preferred_language` | VARCHAR(10) | oui |  | `Darija`, `French`, `MSA` ou `Mixed`. |
| `access_channel` | VARCHAR(10) |  |  | `App`, `Web`, `WhatsApp` ou `Voice`. Toujours `App` ici. |
| `age_confirmed_18plus` | BOOLEAN | oui |  | Doit être vrai : la base refuse une mineure. |
| `registration_date` | DATE | oui |  | Inscription. |
| `last_active_date` | DATE |  |  | Dernier jour d'utilisation. |

## identities

La seule table qui sait qui est la personne. Lue uniquement par la responsable des données, avec une raison écrite dans `access_log`.

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `identity_record_id` | UUID | oui | PK | Numéro de la ligne. |
| `user_pid` | UUID | oui | FK → `users` (CASCADE), U | Personne. |
| `phone_number_enc` | BYTEA | oui |  | Téléphone chiffré (AES-256-GCM). |
| `phone_hash` | CHAR(64) | oui | U | Empreinte HMAC du téléphone, pour retrouver un compte sans déchiffrer. |
| `display_name_enc` | BYTEA |  |  | Prénom ou surnom chiffré. |
| `created_at` | TIMESTAMPTZ | oui |  | Création. |

## consents

Registre des accords. Un accord retiré reste dans la table : c'est une preuve. Un seul accord actif par personne et par usage (index `one_active_consent`).

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `consent_id` | VARCHAR(8) | oui | PK | Numéro (`CS-00001`). |
| `user_pid` | UUID |  | FK → `users` (SET NULL) | Personne. Vidé si le compte est supprimé. |
| `consent_purpose` | VARCHAR(25) | oui |  | Usage. L'application en utilise trois : `Service use`, `Health data`, `Survey`. |
| `consent_version` | VARCHAR(10) | oui |  | Version du texte lu par la personne. |
| `consent_status` | VARCHAR(10) | oui |  | `Given`, `Withdrawn` ou `Expired`. |
| `given_at` | TIMESTAMPTZ | oui |  | Date de l'accord. |
| `withdrawn_at` | TIMESTAMPTZ |  |  | Date du retrait. Remplie si et seulement si le statut est `Withdrawn`. |
| `capture_method` | VARCHAR(20) | oui |  | `In-app`, `Written form` ou `Recorded verbal`. |

## health_profiles

Parcours de soins. Tout est facultatif : une valeur vide veut dire « je préfère ne pas répondre ». Demande l'accord `Health data`.

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `user_pid` | UUID | oui | PK, FK → `users` (CASCADE) | Personne (relation 1–1 avec `users`). |
| `cancer_type` | VARCHAR(25) |  |  | `Breast`, `Cervical`, `Other` ou `Prefer not to say`. |
| `care_phase` | VARCHAR(30) |  |  | Étape du parcours. **Provisoire** (AT-007). |
| `diagnosis_period_band` | VARCHAR(10) |  |  | Ancienneté du diagnostic, par tranche. |
| `diagnosis_year` | SMALLINT |  |  | Année du diagnostic, entre 1950 et aujourd'hui. |
| `facility_type` | VARCHAR(20) |  |  | Hôpital public, clinique privée, étranger. |
| `fertility_info_interest` | BOOLEAN |  |  | Souhaite des informations sur la fertilité : change la fiche proposée à l'accueil. |
| `health_consent_version` | VARCHAR(10) | oui |  | Version de l'accord sous lequel ces données ont été données. |
| `updated_at` | TIMESTAMPTZ | oui |  | Dernière modification. |

## health_profile_treatments

Traitements reçus (attribut multivalué).

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `user_pid` | UUID | oui | PK, FK → `health_profiles` (CASCADE) | Personne. |
| `treatment_type` | VARCHAR(20) | oui | PK | Un des 7 traitements, ou `Prefer not to say`. |

## health_checkins

Un bilan du jour.

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `checkin_id` | UUID | oui | PK | Numéro. |
| `user_pid` | UUID | oui | FK → `users` (CASCADE) | Personne. |
| `checkin_date` | DATE | oui |  | Jour du bilan. |

## checkin_side_effects

Effets ressentis lors d'un bilan (attribut multivalué). Aucun effet : aucune ligne.

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `checkin_id` | UUID | oui | PK, FK → `health_checkins` (CASCADE) | Bilan. |
| `side_effect` | VARCHAR(25) | oui | PK | Effet. **Provisoire** (AT-073). |

## chat_sessions

Une conversation avec le compagnon.

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `session_id` | UUID | oui | PK | Numéro. |
| `user_pid` | UUID | oui | FK → `users` (CASCADE) | Personne. |
| `channel` | VARCHAR(10) | oui |  | Canal, toujours `App` ici. |
| `started_at` | TIMESTAMPTZ | oui |  | Début. |
| `ended_at` | TIMESTAMPTZ |  |  | Fin, remplie quand une nouvelle conversation commence. |

## messages

Messages d'une conversation.

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `message_id` | UUID | oui | PK | Numéro. |
| `session_id` | UUID | oui | FK → `chat_sessions` (CASCADE) | Conversation. |
| `content_id` | VARCHAR(7) |  | FK → `kb_items` (SET NULL) | Fiche citée dans la réponse. |
| `sender_role` | VARCHAR(15) | oui |  | `User`, `AI` ou `Human reviewer`. `AI` désigne le compagnon, qui n'utilise ici que des listes de mots. |
| `message_timestamp` | TIMESTAMPTZ | oui |  | Heure (UTC). |
| `message_text` | TEXT | oui |  | Texte. |
| `detected_language` | VARCHAR(10) |  |  | Langue reconnue. |
| `topic_tag` | VARCHAR(50) |  |  | Sujet reconnu, pour les totaux de la vue d'ensemble. |
| `distress_flag` | BOOLEAN | oui |  | Un mot de détresse a été trouvé. |
| `rephrase_flag` | BOOLEAN | oui |  | La personne a reformulé sa question. |
| `error_flag` | BOOLEAN | oui |  | Réservé aux erreurs techniques. Pas encore utilisé. |
| `response_latency_ms` | INTEGER |  |  | Temps de réponse en millisecondes. |
| `kb_version` | VARCHAR(12) |  |  | État de la bibliothèque au moment de la réponse (`KB-20261223`). |
| `user_feedback` | SMALLINT |  |  | Note de 1 à 5 donnée à la réponse. |

## safety_events

Alertes de sécurité. Conservées pour contrôle après la suppression d'un compte, sans lien avec la personne.

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `event_id` | UUID | oui | PK | Numéro. |
| `user_pid` | UUID |  | FK → `users` (SET NULL) | Personne. |
| `session_id` | UUID |  | FK → `chat_sessions` (SET NULL) | Conversation d'origine. |
| `reviewer_id` | VARCHAR(10) |  | FK → `staff` (RESTRICT) | Qui suit l'alerte. |
| `org_id` | VARCHAR(7) |  | FK → `organisations` (SET NULL) | Service vers lequel la personne est orientée. |
| `trigger_type` | VARCHAR(30) | oui |  | Ce qui a déclenché l'alerte. **Provisoire** (AT-022). |
| `severity` | VARCHAR(10) | oui |  | `Low`, `Medium`, `High` ou `Critical`. |
| `action_taken` | VARCHAR(20) |  |  | Ce qui a été fait. |
| `event_status` | VARCHAR(12) | oui |  | `Open`, `In progress`, `Resolved` ou `Closed`. |
| `flagged_at` | TIMESTAMPTZ | oui |  | Déclenchement. |
| `resolved_at` | TIMESTAMPTZ |  |  | Fin du traitement. La durée est calculée, jamais enregistrée. |
| `referral_outcome` | VARCHAR(10) |  |  | Suite donnée à l'orientation. |

## game_attempts

Une partie de quiz.

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `attempt_id` | UUID | oui | PK | Numéro. |
| `user_pid` | UUID | oui | FK → `users` (CASCADE) | Joueuse. |
| `module_id` | VARCHAR(5) | oui | FK → `game_modules` (RESTRICT) | Quiz. |
| `attempt_number` | SMALLINT | oui |  | 1 pour la première partie, puis 2… |
| `pre_score` | SMALLINT |  |  | Score avant la leçon, sur 100. |
| `quiz_score` | SMALLINT |  |  | Score après la leçon, sur 100. |
| `completion_status` | VARCHAR(10) | oui |  | `Started` ou `Completed`. |
| `completed_at` | TIMESTAMPTZ |  |  | Fin de la partie. |

## survey_responses

Réponses à l'enquête. Demande l'accord `Survey`.

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `response_id` | UUID | oui | PK | Numéro. |
| `user_pid` | UUID | oui | FK → `users` (CASCADE) | Personne. |
| `consent_id` | VARCHAR(8) | oui | FK → `consents` (RESTRICT) | Accord sous lequel elle a répondu. |
| `survey_wave` | VARCHAR(5) | oui |  | Vague de l'enquête (`W1`). Une réponse par vague, règle vérifiée par l'API. |
| `survey_date` | DATE | oui |  | Date. |
| `time_since_diagnosis_band` | VARCHAR(10) |  |  | Ancienneté du diagnostic. Pas encore demandée : ce serait une donnée de santé, donc un autre accord. |
| `quality_of_life_score` | NUMERIC(5,2) |  |  | Score de qualité de vie. Pas encore demandé : le questionnaire doit être fourni. |
| `chifaa_satisfaction` | SMALLINT |  |  | Note de 1 à 5. |
| `open_comments` | TEXT |  |  | Commentaire libre. |

## survey_unmet_needs

Besoins non couverts cités dans l'enquête (attribut multivalué).

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `response_id` | UUID | oui | PK, FK → `survey_responses` (CASCADE) | Réponse. |
| `need` | VARCHAR(15) | oui | PK | Besoin. |

## survey_support_sources

Soutiens cités dans l'enquête (attribut multivalué).

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `response_id` | UUID | oui | PK, FK → `survey_responses` (CASCADE) | Réponse. |
| `source` | VARCHAR(15) | oui | PK | Soutien. |

## data_requests

Demandes des personnes sur leurs données, et incidents.

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `request_id` | VARCHAR(7) | oui | PK | Numéro (`REQ-001`). |
| `user_pid` | UUID |  | FK → `users` (SET NULL) | Personne. |
| `handled_by` | VARCHAR(10) |  | FK → `staff` (RESTRICT) | Qui a traité la demande. |
| `record_type` | VARCHAR(25) | oui |  | Accès, correction, suppression, retrait d'accord ou incident. |
| `received_at` | DATE | oui |  | Réception. |
| `closed_at` | DATE |  |  | Clôture. |
| `outcome` | TEXT |  |  | Réponse donnée. |
| `inpdp_notified` | BOOLEAN | oui |  | L'INPDP a été prévenue (incident). |

## access_log

Journal des accès aux données personnelles. Un déclencheur (trigger) refuse toute modification ou suppression.

| Colonne | Type | Oblig. | Clé | Description |
|---|---|---|---|---|
| `log_id` | UUID | oui | PK | Numéro. |
| `staff_id` | VARCHAR(10) | oui | FK → `staff` (RESTRICT) | Qui. |
| `table_name` | VARCHAR(50) | oui |  | Quelle table. |
| `record_ref` | VARCHAR(50) | oui |  | Quel enregistrement. |
| `action` | VARCHAR(10) | oui |  | `Read`, `Export`, `Edit` ou `Delete`. |
| `purpose` | VARCHAR(20) | oui |  | Pourquoi. Toujours demandé. |
| `accessed_at` | TIMESTAMPTZ | oui |  | Quand. |

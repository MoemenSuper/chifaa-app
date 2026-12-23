# Modèle de données

Les deux schémas s'affichent directement sur GitHub. Le détail de chaque colonne est dans le [dictionnaire](dictionnaire.md).

## Modèle conceptuel (MCD)

Les 16 entités et leurs relations, sans clés ni types.

```mermaid
erDiagram
    PERSONNE ||--|| IDENTITE : "est protégée par"
    PERSONNE ||--o{ ACCORD : donne
    PERSONNE ||--o| PARCOURS_DE_SOINS : décrit
    PERSONNE ||--o{ BILAN : remplit
    PERSONNE ||--o{ CONVERSATION : ouvre
    CONVERSATION ||--|{ MESSAGE : contient
    FICHE |o--o{ MESSAGE : "sert de source à"
    FICHE |o--o| FICHE : remplace
    CONVERSATION ||--o{ ALERTE : déclenche
    PERSONNE ||--o{ ALERTE : concerne
    SERVICE |o--o{ ALERTE : "accueille après"
    PERSONNE ||--o{ PARTIE : joue
    QUIZ ||--o{ PARTIE : "se joue dans"
    PERSONNE ||--o{ REPONSE_ENQUETE : envoie
    ACCORD ||--o{ REPONSE_ENQUETE : autorise
    PERSONNE |o--o{ DEMANDE : fait
    MEMBRE_EQUIPE |o--o{ FICHE : valide
    MEMBRE_EQUIPE |o--o{ ALERTE : suit
    MEMBRE_EQUIPE |o--o{ DEMANDE : traite
    MEMBRE_EQUIPE ||--o{ ACCES : "laisse une trace dans"
```

Comment lire un trait : `||` exactement un, `|o` zéro ou un, `o{` zéro ou plusieurs, `|{` un ou plusieurs.

## Modèle logique (MLD)

21 tables et 25 clés étrangères. Seules les clés sont dessinées.

```mermaid
erDiagram
    staff |o--o{ kb_items : clinical_reviewer
    kb_items |o--o{ kb_items : superseded_by
    organisations ||--o{ organisation_languages : org_id
    users ||--o| identities : user_pid
    users |o--o{ consents : user_pid
    users ||--o| health_profiles : user_pid
    health_profiles ||--o{ health_profile_treatments : user_pid
    users ||--o{ health_checkins : user_pid
    health_checkins ||--o{ checkin_side_effects : checkin_id
    users ||--o{ chat_sessions : user_pid
    chat_sessions ||--o{ messages : session_id
    kb_items |o--o{ messages : content_id
    users |o--o{ safety_events : user_pid
    chat_sessions |o--o{ safety_events : session_id
    staff |o--o{ safety_events : reviewer_id
    organisations |o--o{ safety_events : org_id
    users ||--o{ game_attempts : user_pid
    game_modules ||--o{ game_attempts : module_id
    users ||--o{ survey_responses : user_pid
    consents ||--o{ survey_responses : consent_id
    survey_responses ||--o{ survey_unmet_needs : response_id
    survey_responses ||--o{ survey_support_sources : response_id
    users |o--o{ data_requests : user_pid
    staff |o--o{ data_requests : handled_by
    staff ||--o{ access_log : staff_id
    staff {
        varchar staff_id PK
    }
    kb_items {
        varchar content_id PK
        varchar clinical_reviewer FK
        varchar superseded_by FK
    }
    organisations {
        varchar org_id PK
    }
    organisation_languages {
        varchar org_id PK,FK
        varchar language PK
    }
    game_modules {
        varchar module_id PK
    }
    users {
        uuid user_pid PK
    }
    identities {
        uuid identity_record_id PK
        uuid user_pid FK
    }
    consents {
        varchar consent_id PK
        uuid user_pid FK
    }
    health_profiles {
        uuid user_pid PK,FK
    }
    health_profile_treatments {
        uuid user_pid PK,FK
        varchar treatment_type PK
    }
    health_checkins {
        uuid checkin_id PK
        uuid user_pid FK
    }
    checkin_side_effects {
        uuid checkin_id PK,FK
        varchar side_effect PK
    }
    chat_sessions {
        uuid session_id PK
        uuid user_pid FK
    }
    messages {
        uuid message_id PK
        uuid session_id FK
        varchar content_id FK
    }
    safety_events {
        uuid event_id PK
        uuid user_pid FK
        uuid session_id FK
        varchar reviewer_id FK
        varchar org_id FK
    }
    game_attempts {
        uuid attempt_id PK
        uuid user_pid FK
        varchar module_id FK
    }
    survey_responses {
        uuid response_id PK
        uuid user_pid FK
        varchar consent_id FK
    }
    survey_unmet_needs {
        uuid response_id PK,FK
        varchar need PK
    }
    survey_support_sources {
        uuid response_id PK,FK
        varchar source PK
    }
    data_requests {
        varchar request_id PK
        uuid user_pid FK
        varchar handled_by FK
    }
    access_log {
        uuid log_id PK
        varchar staff_id FK
    }
```

## Trois choix à retenir

1. **L'identité est à part.** `identities` est la seule table qui contient le téléphone et le prénom, chiffrés. Toutes les autres utilisent `user_pid`, un numéro tiré au hasard. C'est la *pseudonymisation*.
2. **Les attributs à plusieurs valeurs ont leur table** (traitements, effets, langues, besoins, soutiens). C'est la première forme normale ([ADR 0005](../adr/0005-association-tables.md)).
3. **La suppression d'un compte est faite par les clés étrangères.** `CASCADE` efface les données personnelles, `SET NULL` garde les preuves (accords, alertes, demandes) sans lien avec la personne, `RESTRICT` protège l'historique de l'équipe.

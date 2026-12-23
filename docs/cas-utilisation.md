# Cas d'utilisation

## Application mobile

```mermaid
flowchart LR
    U((Utilisatrice))
    subgraph Sans compte
        A1[Changer la langue]
        A2[Voir les ressources d'aide]
        A3[Créer un compte<br/>âge, 3 accords séparés, code reçu]
    end
    subgraph Accord Service
        B1[Parler au compagnon]
        B2[Lire les fiches, même hors ligne]
        B3[Chercher un service, même hors ligne]
        B4[Jouer à un quiz]
    end
    subgraph Accord Données de santé
        C1[Décrire son parcours]
        C2[Faire son bilan du jour]
        C3[Voir l'évolution]
    end
    subgraph Accord Enquête
        D1[Donner son avis]
    end
    subgraph Toujours possible
        E1[Donner ou retirer un accord]
        E2[Télécharger ses données]
        E3[Demander la suppression]
    end
    U --> A1 & A2 & A3 & B1 & B2 & B3 & B4 & C1 & C2 & C3 & D1 & E1 & E2 & E3
```

## Espace équipe

```mermaid
flowchart LR
    S((Sécurité)) --> S1[Suivre les alertes] & S2[Orienter vers un service]
    R((Relecture clinique)) --> R1[Valider ou retirer une fiche] & R2[Relire les réponses du compagnon]
    C((Contenus)) --> C1[Écrire une fiche] & C2[Tenir l'annuaire à jour]
    D((Responsable des données)) --> D1[Traiter les demandes] & D2[Lire le registre des accords] & D3[Lire le journal des accès]
    A((Administration)) --> A1[Gérer les comptes] & D3
    S & R & C & D & A --> T[Voir la vue d'ensemble]
```

## Qui peut faire quoi

La règle est écrite au-dessus de chaque point d'entrée de l'API et vérifiée par un test (`AccessRulesTest`).

| Page | Sécurité | Relecture clinique | Contenus | Resp. des données | Administration |
|---|:-:|:-:|:-:|:-:|:-:|
| Alertes | ✓ | | | | |
| Fiches : écrire | | | ✓ | | |
| Fiches : valider, retirer | | ✓ | | | |
| Réponses du compagnon | | ✓ | | | |
| Annuaire | lecture | | ✓ | | |
| Demandes et identité | | | | ✓ | |
| Registre des accords | | | | ✓ | |
| Journal des accès | | | | ✓ | ✓ |
| Comptes de l'équipe | | | | | ✓ |
| Vue d'ensemble | ✓ | ✓ | ✓ | ✓ | ✓ |

## Le cas le plus sensible : la détresse

```mermaid
sequenceDiagram
    actor U as Utilisatrice
    participant App
    participant API
    participant Base
    actor S as Sécurité
    U->>App: « Je n'en peux plus »
    App->>API: POST /chat/messages
    API->>API: cherche les mots de détresse AVANT toute autre règle
    API->>Base: enregistre le message et une alerte
    API-->>App: réponse DISTRESS
    App-->>U: message d'écoute, appel à une personne de confiance, ressources d'aide
    Note over U,App: La réponse dit clairement que personne ne lit en direct.
    S->>API: ouvre la file des alertes
    API->>Base: note cette lecture dans le journal
    S->>API: s'attribue l'alerte, note l'action, la termine
```

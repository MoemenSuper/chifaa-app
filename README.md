# CHIFAA

Application mobile d'accompagnement pour les femmes touchées par le cancer du sein : compagnon conversationnel (darija, français, arabe standard), fiches médicales validées, annuaire de services et espace santé. L'application ne pose aucun diagnostic et oriente vers un humain en cas de détresse.

Projet étudiant (équipe de 3). Toutes les données sont **fictives**.

Le mot شفاء s'écrit avec cinq signes, et la rose sauvage de Zaghouan (*nesri*) a cinq pétales : dans l'application, les pétales remplacent les signes. Le même pétale dessine aussi les carreaux de la bibliothèque et les fleurs des bilans ([ADR 0010](docs/adr/0010-one-petal-draws-everything.md)).

![Page de bienvenue, accueil, bibliothèque, et accueil en arabe la nuit](docs/images/apercu.jpg)

## Statut

L'application, l'API, la base et l'espace équipe fonctionnent ensemble sur un ordinateur. Il reste à remplacer les listes provisoires et à recevoir les numéros d'aide de l'équipe CHIFAA : voir [le journal d'avancement](docs/PROGRESS.md).

## Comment c'est fait

| Dossier | Contenu | Technologie |
|---|---|---|
| [`mobile/`](mobile/) | Application Android, en français et en arabe | Java 17, vues XML, Material 3, Retrofit |
| [`api/`](api/) | API REST et espace équipe (page web) | Java 21, Spring Boot 3.5, SQL écrit à la main |
| [`db/`](db/) | Schéma de la base : 21 tables, 25 clés étrangères | PostgreSQL 17 |

L'application ne parle qu'à l'API, et l'API est la seule à parler à la base. Les droits et les accords sont vérifiés dans l'API, à chaque appel.

## Installation

Il faut : [Docker Desktop](https://www.docker.com/products/docker-desktop/), un JDK 21 (variable `JAVA_HOME`) et Android Studio. Les commandes sont pour PowerShell, depuis la racine du projet.

**1. Créer les secrets locaux et démarrer la base**

```powershell
cd api
.\gradlew createEnv
cd ..
docker compose up -d
```

`createEnv` écrit un fichier `.env` avec des mots de passe tirés au hasard. Il n'est jamais envoyé sur GitHub.

**2. Remplir la base et lancer l'API**

```powershell
cd api
.\gradlew seed
.\gradlew bootRun
```

`seed` **efface la base** puis crée 200 profils fictifs, 56 fiches, 30 services et 500 messages. L'API répond ensuite sur `http://localhost:8000` :

- `/docs` : documentation interactive de l'API ;
- `/backoffice/` : espace équipe.

**3. Lancer l'application**

Ouvrir le dossier `mobile/` dans Android Studio, démarrer un émulateur, puis *Run*. Sur un vrai téléphone connecté au même Wi-Fi, donner l'adresse de l'ordinateur :

```powershell
cd mobile
.\gradlew installDebug -PapiUrl=http://192.168.1.20:8000/
```

### En cas de problème

- **`Unable to establish loopback connection`** avec Gradle : Java n'arrive pas à créer son fichier temporaire. Dans le même terminal, avant la commande :
  ```powershell
  $env:JAVA_TOOL_OPTIONS = "'-Djdk.net.unixdomain.tmpdir=$env:USERPROFILE\.gradle'"
  ```
- **L'émulateur se ferme tout seul** : son rendu graphique logiciel est instable sur certains PC. Dans *Device Manager*, modifier l'appareil et choisir *Graphics : Hardware*.

## Comptes de démonstration

- **Application** : le numéro `00 000 001` a déjà un parcours et des bilans. Pour un nouveau compte, prendre un numéro inventé qui commence par `00`. Aucun SMS n'est envoyé : le code s'affiche à l'écran.
- **Espace équipe** : identifiants `securite`, `clinique`, `contenu`, `donnees` et `admin`. Le mot de passe est la valeur `DEMO_STAFF_PASSWORD` du fichier `.env`.

## Tests

```powershell
cd api
.\gradlew test
```

82 tests : droits de chaque rôle, accords, inscription, données de santé, compagnon, contraintes de la base. La base Docker doit être démarrée ; les tests utilisent une base séparée.

```powershell
cd mobile
.\gradlew connectedDebugAndroidTest
```

5 tests sur émulateur : inscription, refus d'une mineure, bilan du jour, message de détresse, question sur une dose. L'API doit être lancée.

## Documentation

- [Cahier des charges](docs/spec/cahier-des-charges-v2.pdf)
- [Cas d'utilisation et droits de chaque rôle](docs/cas-utilisation.md)
- [Modèle de données (MCD et MLD)](docs/database/modele.md) et [dictionnaire de données](docs/database/dictionnaire.md)
- [Description OpenAPI de l'API](docs/api/openapi.json)
- [Décisions d'architecture (ADR)](docs/adr/)
- [Journal d'avancement](docs/PROGRESS.md)

## Règles du projet

- Aucune donnée réelle, ni dans la base, ni dans les tests, ni dans les démonstrations.
- Aucun mot de passe ni clé dans Git.
- Aucun numéro d'aide inventé : tant que l'équipe CHIFAA ne les a pas fournis, l'application écrit « Numéro à fournir par l'équipe CHIFAA ».
- Les fiches portent la mention « Contenu fictif – non validé ».

## Licence

[AGPL-3.0](LICENSE). Le cahier des charges (`docs/spec/`) appartient à ses auteurs et n'est pas couvert par cette licence. Les polices Aref Ruqaa et Readex Pro sont sous [licence SIL OFL](mobile/licenses/).

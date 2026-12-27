# Progress log

One entry per work session, newest first. Done / Next / Blocked.

## 2026-12-27

**Done**
- `docker compose up` refused `compose.yaml` (a colon without quotes). Fixed: installing on a new computer was blocked at step 1.
- Companion: "je veux en finir" and two similar phrases did not open the help card. Added, with tests. The list is still PROVISIONAL.
- Arabic: addresses and phone numbers were shown in the wrong order. Fixed; the app builds, but the page was not looked at again on a phone.

**Next**: same list as on 2026-12-23.

## 2026-12-23

**Done**
- Decisions written down: ADR 0001 to 0010. Everything is in Java: the app (0003) and the API (0004).
- Database: 21 tables, 25 foreign keys, seeded with fictional data. Data model and data dictionary in `docs/database/`.
- API: sign-up with a simulated SMS, consents, health space, library, directory, companion, quizzes, survey, export and deletion of personal data, and everything the team pages need. 49 paths, described in `docs/api/openapi.json`.
- Android app: modules M1 to M9, in French and Arabic, light and dark, with adjustable text size, app lock and offline reading.
- Second design pass (ADR 0010): the name written with petals, a wall of tiles for the library, check-ins as a garden, new icons and palette, on the app and on the staff page.
- Back-office web page for the five roles (B1 to B7) at `/backoffice/`.
- Tests: 82 on the API, 5 on the emulator (sign-up, minor, check-in, distress, dosage). Android lint reports no error.

**Checked by hand on the emulator**: most screens in French, the main ones in Arabic and in dark mode, the largest text size, the app without a network, the lock, the JSON export to a file, the withdrawal of a consent.

**Not looked at yet**: the list of past conversations, the end of the survey, the CSV export, and the health and quiz pages in Arabic. After the second design pass, the app lock, the offline mode and the care form were not looked at again.

**Next**
- Each member reads one part and explains it to the others: `db/`, `api/`, `mobile/`.
- Have the Tunisian and Arabic texts read by someone who writes them well.
- Try the app on a real phone, and with TalkBack.
- Replace the provisional lists (see Blocked), then update `schema.sql`, `codes.xml`, `labels.js` and the dictionary together.

**Blocked: we need something from someone else**
- Data catalogue v0.5: values of AT-007 (care phase), AT-022 (trigger type), AT-044 (source type), AT-073 (side effects), and the official list of topics (Q-08).
- Distress words validated by the supervisor. The current list is ours and is marked PROVISIONAL.
- Help numbers from the CHIFAA team. None is invented: the app says they are still to come.
- Quality-of-life questions of the survey.
- Question for the teacher: is a web page fine for the back-office, or is it expected inside the Android app (ADR 0008)?
- Team OK on AGPL-3.0 (ADR 0002).

## 2026-12-01

**Done**
- Read the spec (`docs/spec/cahier-des-charges-v2.pdf`).
- Set up the repo skeleton: README, ADR template, this log.
- Agreed how we document: ADRs for hard-to-reverse decisions, this log for everything else. Code and working docs in English; graded deliverables (README) in French.

- Published the repo on GitHub as `chifaa-app` (public, SHA-1).
- Chose the **AGPL-3.0** license (copyleft, also covers code run on a server). Waiting for the team's OK.

**Next**
- Write ADR 0001: "We record architecture decisions".
- Add the LICENSE file (AGPL-3.0); write ADR 0002 for the license choice.
- Confirm with the team: English working docs OK? AGPL-3.0 OK?
- Then: think about the UI, split work across the team members.

**Blocked**
- Nothing.

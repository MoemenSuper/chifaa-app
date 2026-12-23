import { api, date, h, run, say, time } from "./app.js";
import { LABELS, label } from "./labels.js";

const STEWARD = "Data steward", CLINICIAN = "Clinical reviewer", SAFETY = "Safety reviewer", CONTENT = "Content team", ADMIN = "Admin";

// ---- Small building blocks ----

const head = (title, text, ...actions) => h("div", { className: "head" },
  h("div", {}, h("h1", {}, title), h("p", { className: "soft" }, text)), actions.length ? h("div", {}, actions) : null);

const button = (text, action, className = "") => h("button", { type: "button", className, onclick: run(action) }, text);

const options = (list, selected, empty) => [
  empty != null && h("option", { value: "" }, empty),
  ...Object.entries(LABELS[list]).map(([code, name]) => h("option", { value: code, selected: code === selected }, name)),
];

const select = (text, name, list, selected, empty) =>
  h("label", {}, text, h("select", { name, required: empty == null }, options(list, selected, empty)));

const input = (text, name, props = {}) => h("label", {}, text, h("input", { name, required: true, ...props }));

/** Opens a form over the page. "save" receives the values; an empty field is sent as null. */
function dialog(title, fields, action, save) {
  const form = h("form", {
    onsubmit: run(async () => {
      const data = new FormData(form);
      await save(Object.fromEntries([...data.keys()].map(key => [key, data.get(key).trim() || null])), data);
      box.close();
    }),
  }, h("h2", {}, title), fields, h("div", { className: "end" },
    h("button", { type: "button", onclick: () => box.close() }, action ? "Annuler" : "Fermer"),
    action && h("button", { className: "primary" }, action)));
  const box = h("dialog", { onclose: () => box.remove() }, form);
  document.body.append(box);
  box.showModal();
  return box;
}

/** A list with a search field and one optional filter. "row" builds the inside of a line. */
function list(items, { row, words, filter, empty }) {
  const search = h("input", { type: "search", placeholder: "Chercher", "aria-label": "Chercher", oninput: () => draw() });
  const choice = filter && h("select", { "aria-label": filter.name, onchange: () => draw() }, options(filter.list, null, filter.name));
  const rows = h("ul", { className: "rows" });
  const none = h("p", { className: "empty" }, empty);
  const plain = text => text.toLowerCase().normalize("NFD").replace(/\p{M}/gu, "");
  const draw = () => {
    const kept = items.filter(item => plain(words(item)).includes(plain(search.value))
      && (!choice?.value || filter.of(item) === choice.value));
    rows.replaceChildren(...kept.map(item => h("li", {}, row(item))));
    none.hidden = kept.length > 0;
  };
  draw();
  return [h("div", { className: "tools" }, search, choice), rows, none];
}

const table = (columns, items, cells) => items.length === 0 ? h("p", { className: "empty" }, "Rien à afficher.")
  : h("div", { className: "scroll" }, h("table", {},
    h("thead", {}, h("tr", {}, columns.map(name => h("th", { scope: "col" }, name)))),
    h("tbody", {}, items.map(item => h("tr", {}, cells(item).map(cell => cell instanceof Node ? h("td", {}, cell) : h("td", { className: "code" }, cell ?? "–")))))));

const short = pid => pid ? pid.slice(0, 8) : "effacé";

// ---- B3. Safety ----

async function safety(refresh, me) {
  const events = await api("GET", "/staff/safety-events");
  const waiting = events.filter(e => e.event_status === "Open").length;
  const row = event => [
    h("div", {},
      h("h3", {}, label("trigger", event.trigger_type)),
      h("div", { className: "meta" },
        h("span", { className: "tag" + (["Critical", "High"].includes(event.severity) ? " strong" : "") }, "Gravité " + label("severity", event.severity).toLowerCase()),
        h("span", { className: "tag" + (event.resolved_at ? " good" : "") }, label("status", event.event_status)),
        h("span", {}, "Reçue le " + time(event.flagged_at)),
        h("span", {}, event.reviewer_id ? "Suivie par " + event.reviewer_id : "Personne ne la suit"),
        event.resolution_hours != null && h("span", {}, `Traitée en ${event.resolution_hours.toLocaleString("fr")} h`))),
    h("div", { className: "do" },
      event.reviewer_id !== me.staff_id && !event.resolved_at && button("Je m’en occupe", async () => {
        await api("POST", `/staff/safety-events/${event.event_id}/assign`, { reviewer_id: me.staff_id });
        await refresh();
      }),
      button("Ouvrir", () => openEvent(event, refresh), "outline")),
  ];
  return [
    head("Alertes", waiting ? `${waiting} à traiter. Les plus graves sont en premier.` : "Aucune alerte n’attend."),
    ...list(events, {
      row, empty: "Aucune alerte.",
      words: e => [label("trigger", e.trigger_type), label("severity", e.severity), e.reviewer_id].join(" "),
      filter: { name: "Tous les états", list: "status", of: e => e.event_status },
    }),
  ];
}

async function openEvent(event, refresh) {
  const [messages, reviewers, services] = await Promise.all([
    api("GET", `/staff/safety-events/${event.event_id}/messages`),
    api("GET", "/staff/safety-events/reviewers"),
    api("GET", "/staff/organisations"),
  ]);
  dialog(label("trigger", event.trigger_type), [
    h("p", { className: "soft" }, "Seuls les messages qui ont déclenché l’alerte sont visibles. Cette lecture est enregistrée dans le journal."),
    messages.length ? messages.map(m => h("div", { className: "quote" },
      h("p", { dir: "auto" }, m.message_text), h("p", { className: "soft" }, time(m.message_timestamp))))
      : h("p", { className: "quote" }, "Le message a été effacé avec le compte."),
    h("div", { className: "pair" },
      h("label", {}, "Suivie par", h("select", { name: "reviewer" }, h("option", { value: "" }, "Personne"),
        reviewers.map(id => h("option", { value: id, selected: id === event.reviewer_id }, id)))),
      select("État", "event_status", "status", event.event_status),
      select("Action faite", "action_taken", "action", event.action_taken, "Pas encore"),
      select("Suite de l’orientation", "referral_outcome", "referral", event.referral_outcome, "Pas encore connue")),
    h("label", {}, "Service vers lequel la personne est orientée", h("select", { name: "org_id" }, h("option", { value: "" }, "Aucun"),
      services.map(s => h("option", { value: s.org_id, selected: s.org_id === event.org_id }, `${s.org_name}, ${label("governorate", s.governorate)}`)))),
  ], "Enregistrer", async ({ reviewer, ...changes }) => {
    if (reviewer && reviewer !== event.reviewer_id) {
      await api("POST", `/staff/safety-events/${event.event_id}/assign`, { reviewer_id: reviewer });
      if (changes.event_status === "Open") changes.event_status = "In progress";
    }
    await api("PUT", `/staff/safety-events/${event.event_id}`, changes);
    say("Alerte mise à jour.");
    await refresh();
  });
}

// ---- B2 and B4. Sheets ----

async function sheets(refresh, me) {
  const items = await api("GET", "/staff/contents");
  const writer = me.role === CONTENT;
  const drafts = items.filter(s => s.approval_status === "Draft").length;
  const row = sheet => [
    h("div", {},
      h("h3", { dir: "auto" }, sheet.title),
      h("div", { className: "meta" },
        h("span", { className: "tag" + (sheet.approval_status === "Clinically approved" ? " good" : "") }, label("approval", sheet.approval_status)),
        h("span", {}, label("topic", sheet.topic)), h("span", {}, label("language", sheet.language)),
        h("span", {}, `${sheet.content_id} ${sheet.content_version}`),
        sheet.expiry_date && h("span", {}, "Expire le " + date(sheet.expiry_date)),
        sheet.superseded_by && h("span", {}, "Remplacée par " + sheet.superseded_by))),
    h("div", { className: "do" },
      writer && sheet.approval_status !== "Retired" && !sheet.superseded_by && button("Modifier", () => writeSheet(sheet, refresh)),
      button("Lire", () => readSheet(sheet, me, refresh), "outline")),
  ];
  return [
    head("Fiches", `${drafts} brouillon${drafts > 1 ? "s" : ""} à relire. Une fiche n’est visible dans l’application qu’une fois validée.`,
      writer && button("Écrire une fiche", () => writeSheet(null, refresh), "primary")),
    ...list(items, {
      row, empty: "Aucune fiche.", words: s => [s.title, label("topic", s.topic), s.content_id].join(" "),
      filter: { name: "Tous les états", list: "approval", of: s => s.approval_status },
    }),
  ];
}

function writeSheet(sheet, refresh) {
  const approved = sheet?.approval_status === "Clinically approved";
  dialog(sheet ? "Modifier la fiche" : "Écrire une fiche", [
    approved && h("p", { className: "quote" }, "Cette fiche est en ligne. Vos changements créent un nouveau brouillon : l’ancienne version reste visible jusqu’à la validation."),
    input("Titre", "title", { value: sheet?.title ?? "", maxLength: 200, dir: "auto" }),
    h("div", { className: "pair" }, select("Sujet", "topic", "topic", sheet?.topic), select("Langue", "language", "language", sheet?.language ?? "French")),
    h("label", {}, "Texte", h("textarea", { name: "content_text", required: true, dir: "auto", value: sheet?.content_text ?? "" })),
    h("div", { className: "pair" }, select("Type de source", "source_type", "source", sheet?.source_type), input("Source", "source_reference", { value: sheet?.source_reference ?? "" })),
  ], "Enregistrer le brouillon", async values => {
    await (sheet ? api("PUT", "/staff/contents/" + sheet.content_id, values) : api("POST", "/staff/contents", values));
    say("Brouillon enregistré.");
    await refresh();
  });
}

function readSheet(sheet, me, refresh) {
  const clinician = me.role === CLINICIAN;
  const box = dialog(sheet.title, [
    sheet.is_fictional && h("p", { className: "warn" }, "Contenu fictif – non validé"),
    h("p", { className: "text", dir: "auto" }, sheet.content_text),
    h("p", { className: "soft" }, [label("source", sheet.source_type) + " : " + sheet.source_reference,
      sheet.evidence_level && "Niveau de preuve : " + label("evidence", sheet.evidence_level),
      sheet.local_applicability && label("applicability", sheet.local_applicability),
      sheet.clinical_reviewer && `Validée par ${sheet.clinical_reviewer} le ${date(sheet.review_date)}`].filter(Boolean).join(". ") + "."),
    clinician && h("div", { className: "do" },
      sheet.approval_status === "Draft" && button("Valider", () => { box.close(); approve(sheet, refresh); }, "primary"),
      sheet.approval_status !== "Retired" && button(sheet.approval_status === "Draft" ? "Refuser" : "Retirer de l’application", () => { box.close(); retire(sheet, refresh); }, "outline")),
  ]);
}

function approve(sheet, refresh) {
  const inOneYear = new Date(); inOneYear.setFullYear(inOneYear.getFullYear() + 1);
  dialog("Valider la fiche", [
    h("p", { className: "quote", dir: "auto" }, sheet.title),
    h("div", { className: "pair" },
      select("Niveau de preuve", "evidence_level", "evidence"),
      select("Adaptée à la Tunisie ?", "local_applicability", "applicability")),
    input("À revoir avant le", "expiry_date", { type: "date", value: inOneYear.toISOString().slice(0, 10) }),
    h("p", { className: "soft" }, "Votre identifiant sera enregistré comme relecture clinique. Après cette date, la fiche disparaît de l’application."),
  ], "Valider et publier", async values => {
    await api("POST", `/staff/contents/${sheet.content_id}/approve`, values);
    say("La fiche est en ligne.");
    await refresh();
  });
}

const retire = (sheet, refresh) => dialog("Retirer cette fiche ?", [
  h("p", { className: "quote", dir: "auto" }, sheet.title),
  h("p", {}, "Elle ne sera plus visible ni utilisée par le compagnon. Pour la remettre, il faudra écrire une nouvelle fiche."),
], "Retirer", async () => {
  await api("POST", `/staff/contents/${sheet.content_id}/retire`);
  say("Fiche retirée.");
  await refresh();
});

async function answers() {
  const items = await api("GET", "/staff/answers");
  return [
    head("Réponses du compagnon", "Les moins bien notées en premier. Rien ne permet de savoir qui a posé la question."),
    ...list(items, {
      empty: "Aucune réponse notée.", words: a => a.question + " " + a.answer,
      row: a => [h("div", {}, h("h3", { dir: "auto" }, a.question),
        h("div", { className: "meta" }, h("span", { className: "tag" }, `Note ${a.user_feedback} sur 5`),
          h("span", {}, a.content_id ? "Fiche " + a.content_id : "Sans fiche"), h("span", {}, date(a.message_timestamp)))),
      h("div", { className: "do" }, button("Lire", () => dialog("Réponse donnée", [
        h("p", { className: "quote", dir: "auto" }, a.question), h("p", { className: "text", dir: "auto" }, a.answer)]), "outline"))],
    }),
  ];
}

// ---- B5. Directory ----

async function directory(refresh) {
  const items = await api("GET", "/staff/organisations");
  const old = items.filter(s => s.needs_check).length;
  return [
    head("Annuaire", old ? `${old} service${old > 1 ? "s" : ""} non vérifié${old > 1 ? "s" : ""} depuis plus de 12 mois, en premier dans la liste.` : "Tous les services ont été vérifiés cette année.",
      button("Ajouter un service", () => editService(null, refresh), "primary")),
    ...list(items, {
      empty: "Aucun service.", words: s => [s.org_name, label("governorate", s.governorate)].join(" "),
      filter: { name: "Tous les types", list: "service", of: s => s.service_type },
      row: s => [h("div", {}, h("h3", {}, s.org_name),
        h("div", { className: "meta" }, h("span", { className: "tag " + (s.needs_check ? "strong" : "good") }, (s.needs_check ? "À revérifier, vu le " : "Vérifié le ") + date(s.verified_date)),
          h("span", {}, label("service", s.service_type)), h("span", {}, label("governorate", s.governorate)), s.contact_phone && h("span", {}, s.contact_phone))),
      h("div", { className: "do" }, button("Modifier", () => editService(s, refresh)),
        button("Je viens de vérifier", () => dialog("Service vérifié", [h("p", { className: "quote" }, s.org_name),
          select("Comment ?", "verification_method", "verification", s.verification_method)], "Enregistrer", async values => {
          await api("POST", `/staff/organisations/${s.org_id}/verify`, values);
          say("Date de vérification mise à jour.");
          await refresh();
        }), "outline"))],
    }),
  ];
}

function editService(service, refresh) {
  dialog(service ? "Modifier le service" : "Ajouter un service", [
    input("Nom", "org_name", { value: service?.org_name ?? "", maxLength: 200 }),
    h("div", { className: "pair" }, select("Type", "service_type", "service", service?.service_type), select("Gouvernorat", "governorate", "governorate", service?.governorate),
      input("Téléphone", "contact_phone", { value: service?.contact_phone ?? "", maxLength: 20, required: false }), select("Coût", "cost", "cost", service?.cost ?? "Unknown")),
    input("Adresse", "address", { value: service?.address ?? "", required: false }),
    h("fieldset", {}, h("legend", {}, "Langues parlées"), h("div", { className: "checks" }, Object.entries(LABELS.language).map(([code, name]) =>
      h("label", {}, h("input", { type: "checkbox", name: "languages", value: code, checked: service?.service_languages.includes(code) ?? false }), name)))),
    select("Comment avez-vous vérifié ces informations ?", "verification_method", "verification", service?.verification_method),
  ], "Enregistrer", async (values, data) => {
    delete values.languages;
    values.service_languages = data.getAll("languages");
    if (values.service_languages.length === 0) throw new Error("Choisissez au moins une langue.");
    await (service ? api("PUT", "/staff/organisations/" + service.org_id, values) : api("POST", "/staff/organisations", values));
    say("Service enregistré.");
    await refresh();
  });
}

// ---- B1 and B6. Personal data ----

async function requests(refresh) {
  const items = await api("GET", "/staff/requests");
  const open = items.filter(r => !r.closed_at).length;
  return [
    head("Demandes", open ? `${open} en attente de réponse.` : "Tout est traité.", button("Déclarer un incident", () => dialog("Déclarer un incident", [
      h("label", {}, "Que s’est-il passé ?", h("textarea", { name: "outcome", required: true })),
      h("div", { className: "checks" }, h("label", {}, h("input", { type: "checkbox", name: "inpdp_notified", value: "yes" }), "L’INPDP a été prévenue")),
    ], "Enregistrer", async values => {
      await api("POST", "/staff/requests/incident", { outcome: values.outcome, inpdp_notified: values.inpdp_notified === "yes" });
      say("Incident enregistré.");
      await refresh();
    }), "outline")),
    ...list(items, {
      empty: "Aucune demande.", words: r => [label("request", r.record_type), r.request_id, r.user_pid].join(" "),
      filter: { name: "Tous les types", list: "request", of: r => r.record_type },
      row: r => [h("div", {}, h("h3", {}, label("request", r.record_type)),
        h("div", { className: "meta" }, h("span", { className: "tag" + (r.closed_at ? " good" : " strong") }, r.closed_at ? "Close le " + date(r.closed_at) : "En attente"),
          h("span", {}, r.request_id), h("span", {}, "Reçue le " + date(r.received_at)), h("span", {}, "Personne " + short(r.user_pid)),
          r.outcome && h("span", {}, r.outcome))),
      h("div", { className: "do" }, !r.closed_at && [
        r.user_pid && button("Voir l’identité", () => identity(r)),
        r.record_type === "Deletion request" ? button("Supprimer le compte", () => deleteAccount(r, refresh), "outline")
          : button("Clore", () => dialog("Clore la demande", [input("Réponse donnée", "outcome")], "Clore", async values => {
            await api("POST", `/staff/requests/${r.request_id}/close`, values);
            say("Demande close.");
            await refresh();
          }), "outline")])],
    }),
  ];
}

/** The purpose is asked before anything is shown, and it goes to the access log. */
const identity = request => dialog("Voir l’identité", [
  h("p", {}, "Le numéro et le prénom sont chiffrés. Dites pourquoi vous en avez besoin : votre réponse est enregistrée dans le journal."),
  select("Raison", "purpose", "logPurpose", "Support"),
], "Afficher", async ({ purpose }) => {
  const person = await api("GET", `/staff/requests/${request.request_id}/identity?purpose=${encodeURIComponent(purpose)}`);
  dialog("Identité", [h("p", {}, "Téléphone : " + person.phone_number), h("p", {}, "Prénom : " + (person.display_name ?? "non donné"))]);
});

const deleteAccount = (request, refresh) => dialog("Supprimer ce compte ?", [
  h("p", { className: "warn" }, "Cette action est définitive."),
  h("p", {}, "L’identité, le profil, les données de santé et les conversations sont effacés. La preuve des accords et de cette demande reste, sans lien avec la personne."),
  h("label", {}, `Écrivez ${request.request_id} pour confirmer`, h("input", { name: "check", required: true, pattern: request.request_id, autocomplete: "off" })),
], "Supprimer définitivement", async () => {
  await api("POST", `/staff/requests/${request.request_id}/delete-account`);
  say("Compte supprimé.");
  await refresh();
});

const consents = async () => [
  head("Registre des accords", "Les 200 derniers. Un accord retiré reste dans le registre : c’est une preuve."),
  table(["Numéro", "Personne", "Pour", "État", "Donné le", "Retiré le", "Texte"], await api("GET", "/staff/consents"), c => [
    c.consent_id, short(c.user_pid), label("purpose", c.consent_purpose), label("consent", c.consent_status), date(c.given_at), date(c.withdrawn_at), c.consent_version]),
];

const accessLog = async () => [
  head("Journal des accès", "Qui a vu quoi, quand et pourquoi. Personne ne peut modifier ni effacer une ligne."),
  table(["Quand", "Qui", "Action", "Données", "Référence", "Raison"], await api("GET", "/staff/access-log"), l => [
    time(l.accessed_at), l.staff_id, label("logAction", l.action), l.table_name, l.record_ref?.slice(0, 13), label("logPurpose", l.purpose)]),
];

// ---- Accounts ----

async function accounts(refresh, me) {
  const items = await api("GET", "/staff/accounts");
  return [
    head("Comptes de l’équipe", "Un compte n’est jamais supprimé, seulement désactivé : ses actions passées gardent un nom.",
      button("Créer un compte", () => dialog("Créer un compte", [
        h("div", { className: "pair" }, input("Numéro (par exemple CR-03)", "staff_id"), input("Identifiant", "login", { autocomplete: "off" })),
        select("Rôle", "role", "role"),
        input("Mot de passe provisoire (12 caractères au moins)", "password", { type: "password", minLength: 12, maxLength: 72, autocomplete: "new-password" }),
      ], "Créer", async values => {
        await api("POST", "/staff/accounts", values);
        say("Compte créé.");
        await refresh();
      }), "primary")),
    ...list(items, {
      empty: "Aucun compte.", words: a => [a.login, a.staff_id, label("role", a.role)].join(" "),
      filter: { name: "Tous les rôles", list: "role", of: a => a.role },
      row: a => [h("div", {}, h("h3", {}, a.login), h("div", { className: "meta" },
        h("span", { className: "tag" + (a.active ? " good" : "") }, a.active ? "Actif" : "Désactivé"), h("span", {}, a.staff_id), h("span", {}, label("role", a.role)),
        h("span", {}, "Créé le " + date(a.created_at)))),
      h("div", { className: "do" }, a.staff_id !== me.staff_id && button(a.active ? "Désactiver" : "Réactiver", async () => {
        await api("POST", `/staff/accounts/${a.staff_id}/${a.active ? "deactivate" : "activate"}`);
        await refresh();
      }, "outline"))],
    }),
  ];
}

// ---- B7. Dashboard ----

const HIDDEN = "moins de 5 personnes";
const number = value => value == null ? HIDDEN : value.toLocaleString("fr");

function bars(title, text, list, figures) {
  const most = Math.max(1, ...figures.map(f => f.value ?? 0));
  return h("section", {}, h("h2", {}, title), h("p", { className: "soft" }, text),
    h("table", { className: "bars" }, h("tbody", {}, figures.map(({ label: code, value }) => {
      const bar = h("span", { className: "bar", "aria-hidden": "true" });
      if (value != null) bar.style.width = `${68 * value / most}%`;
      return h("tr", {}, h("th", { scope: "row" }, label(list, code)),
        h("td", {}, value != null && bar, h("span", { className: value == null ? "soft" : "" }, number(value))));
    }))));
}

async function dashboard() {
  const d = await api("GET", "/staff/dashboard");
  return [
    head("Vue d’ensemble", "Des totaux, jamais de personnes. Un chiffre qui concerne moins de 5 personnes est caché."),
    h("div", { className: "figures" },
      h("div", { className: "figure" }, h("strong", {}, number(d.active_users)), "personnes actives en 30 jours"),
      h("div", { className: "figure" }, h("strong", {}, d.average_rating == null ? "–" : number(d.average_rating) + " sur 5"), "note moyenne des réponses du compagnon")),
    h("div", { className: "charts" },
      bars("De quoi parlent-elles ?", "Questions posées au compagnon, par sujet", "topic", d.topics),
      bars("Où en sont les alertes ?", "Alertes de sécurité, par état", "status", d.safety_events)),
  ];
}

/** Hiding a page is only comfort: the API checks the role again for every call. */
export const PAGES = [
  { id: "alertes", name: "Alertes", roles: [SAFETY], open: safety },
  { id: "demandes", name: "Demandes", roles: [STEWARD], open: requests },
  { id: "fiches", name: "Fiches", roles: [CONTENT, CLINICIAN], open: sheets },
  { id: "reponses", name: "Réponses du compagnon", roles: [CLINICIAN], open: answers },
  { id: "annuaire", name: "Annuaire", roles: [CONTENT], open: directory },
  { id: "comptes", name: "Comptes", roles: [ADMIN], open: accounts },
  { id: "accords", name: "Registre des accords", roles: [STEWARD], open: consents },
  { id: "journal", name: "Journal des accès", roles: [STEWARD, ADMIN], open: accessLog },
  { id: "ensemble", name: "Vue d’ensemble", open: dashboard },
];

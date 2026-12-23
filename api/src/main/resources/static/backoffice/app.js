import { label } from "./labels.js";
import { PAGES } from "./pages.js";

const TOKEN = "chifaa-staff";
const ERRORS = {
  wrong_login: "Identifiant ou mot de passe incorrect.",
  wrong_code: "Ce code n’est pas le bon.",
  code_expired: "Ce code a expiré. Reconnectez-vous.",
  too_many_tries: "Trop d’essais. Réessayez dans quelques minutes.",
  role_not_allowed: "Votre rôle ne donne pas accès à cette action.",
  already_exists: "Cet élément existe déjà.",
  already_closed: "Cette demande est déjà close.",
  not_a_draft: "Seul un brouillon peut être validé.",
  newer_version_exists: "Cette fiche est retirée ou a déjà une version plus récente.",
  action_required: "Attribuez l’alerte et indiquez l’action avant de la terminer.",
  own_account: "Vous ne pouvez pas désactiver votre propre compte.",
  not_found: "Cet élément n’existe plus.",
};

/** Builds an element. Text is always set as text, never as HTML, so nothing typed by a user can run. */
export function h(tag, props = {}, ...children) {
  const element = document.createElement(tag);
  for (const [name, value] of Object.entries(props)) {
    if (name.startsWith("on")) element.addEventListener(name.slice(2), value);
    else if (name in element && name !== "list") element[name] = value;
    else if (value !== null && value !== false) element.setAttribute(name, value);
  }
  element.append(...children.flat(Infinity).filter(child => child != null && child !== false));
  return element;
}

export async function api(method, path, body) {
  let response;
  try {
    response = await fetch(path, {
      method,
      headers: {
        ...(body && { "Content-Type": "application/json" }),
        ...(sessionStorage[TOKEN] && { Authorization: "Bearer " + sessionStorage[TOKEN] }),
      },
      body: body && JSON.stringify(body),
    });
  } catch {
    throw new Error("Le serveur ne répond pas.");
  }
  const text = await response.text();
  const data = text ? JSON.parse(text) : null;
  if (response.ok) return data;
  if (response.status === 401 && sessionStorage[TOKEN]) logOut();
  throw new Error(ERRORS[data?.error] ?? "Cette action n’a pas pu être faite. Vérifiez les champs.");
}

export function say(message) {
  const line = h("p", {}, message);
  document.getElementById("notice").replaceChildren(line);
  setTimeout(() => line.remove(), 5000);
}

/** Runs an action from a button: blocks a second click, shows the error if any. */
export const run = action => async event => {
  event?.preventDefault();
  const button = event?.submitter ?? event?.currentTarget;
  if (button) button.disabled = true;
  try {
    await action(event);
  } catch (error) {
    say(error.message);
  } finally {
    if (button) button.disabled = false;
  }
};

const day = new Intl.DateTimeFormat("fr", { day: "numeric", month: "short", year: "numeric" });
const moment = new Intl.DateTimeFormat("fr", { day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" });
export const date = iso => iso ? day.format(new Date(iso)) : "–";
export const time = iso => iso ? moment.format(new Date(iso)) : "–";

function login() {
  const root = document.getElementById("app");
  const form = h("form", {
    onsubmit: run(async () => {
      const values = Object.fromEntries(new FormData(form));
      const answer = await api("POST", "/staff/login", values);
      if (answer.token) await enter(answer.token);
      else secondFactor(form, answer);
    }),
  },
    h("div", { className: "wordmark", lang: "ar" }, "شفاء"),
    h("div", {}, h("h1", {}, "Espace équipe"), h("p", { className: "soft" }, "Réservé aux membres de l’équipe Chifaa.")),
    h("label", {}, "Identifiant", h("input", { name: "login", autocomplete: "username", required: true, autofocus: true })),
    h("label", {}, "Mot de passe", h("input", { name: "password", type: "password", autocomplete: "current-password", required: true })),
    h("button", { className: "primary" }, "Continuer"));
  root.replaceChildren(h("div", { className: "login" },
    h("div", { className: "flower" }, h("img", { src: "rose.svg", alt: "" })), form));
}

function secondFactor(previous, { ticket, code }) {
  const form = h("form", {
    onsubmit: run(async () => {
      const typed = new FormData(form).get("code").trim();
      await enter((await api("POST", "/staff/login/code", { ticket, code: typed })).token);
    }),
  },
    h("h1", {}, "Deuxième étape"),
    h("p", {}, "Entrez le code reçu pour confirmer que c’est bien vous."),
    h("p", { className: "sms" }, "Envoi simulé : votre code est " + code),
    h("label", {}, "Code à 6 chiffres", h("input", { name: "code", inputMode: "numeric", autocomplete: "one-time-code", maxLength: 6, required: true })),
    h("button", { className: "primary" }, "Entrer"),
    h("button", { type: "button", onclick: login }, "Revenir en arrière"));
  previous.replaceWith(form);
  form.elements.code.focus();
}

async function enter(token) {
  sessionStorage[TOKEN] = token;
  await start();
}

function logOut() {
  sessionStorage.removeItem(TOKEN);
  history.replaceState(null, "", location.pathname);
  login();
}

async function start() {
  const me = await api("GET", "/staff/me");
  const pages = PAGES.filter(page => !page.roles || page.roles.includes(me.role));
  const main = h("main", { id: "main", tabIndex: -1 });
  const nav = h("nav", { "aria-label": "Rubriques" });
  const show = async () => {
    const page = pages.find(p => "#" + p.id === location.hash) ?? pages[0];
    nav.replaceChildren(...pages.map(p => h("button", {
      "aria-current": p === page ? "page" : null, onclick: () => { location.hash = p.id; },
    }, p.name)));
    document.title = page.name + ", Chifaa";
    main.replaceChildren(h("p", { className: "empty" }, "Un instant…"));
    try {
      const content = await page.open(show, me);
      main.replaceChildren(...content);
    } catch (error) {
      main.replaceChildren(h("p", { className: "empty" }, error.message), h("button", { className: "outline", onclick: show }, "Réessayer"));
    }
  };
  window.onhashchange = show;
  document.getElementById("app").replaceChildren(h("div", { className: "shell" },
    h("header", { className: "side" },
      h("div", { className: "wordmark", lang: "ar" }, "شفاء"),
      h("p", { className: "soft" }, label("role", me.role) + ", " + me.staff_id),
      nav,
      h("button", { className: "out", onclick: logOut }, "Se déconnecter")),
    main));
  await show();
}

if (sessionStorage[TOKEN]) start().catch(logOut);
else login();

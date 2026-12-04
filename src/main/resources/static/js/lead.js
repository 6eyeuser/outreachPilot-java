import { api } from "./api.js?v=20261204e";
import { renderFooter, renderNav } from "./nav.js?v=20261204e";
import {
  emailStatusBadge,
  esc,
  notice,
  relativeTime,
  scoreBadge,
  setChildren,
  shortDate,
  stageBadge,
  stageLabel,
} from "./util.js?v=20261204e";

window.PageModules = window.PageModules || {};

window.PageModules.lead = function initLead(appContent) {
  renderNav();
  renderFooter();

  const id = new URLSearchParams(window.location.search).get("id");
  const root = appContent.querySelector("#lead");
  if (!root) return;

const MOVES = {
  new: ["contacted", "lost", "suppressed"],
  contacted: ["replied", "lost", "suppressed"],
  replied: ["meeting", "contacted", "lost", "suppressed"],
  meeting: ["won", "lost", "suppressed"],
  lost: ["contacted"],
  won: [],
  suppressed: [],
};

let message = "";
let contactFormOpen = false;

function stageActions(stage) {
  const moves = MOVES[stage] ?? [];
  if (moves.length === 0) {
    return `<p class="tiny muted">${
      stage === "suppressed" ? "Suppressed leads are terminal." : "No further transitions."
    }</p>`;
  }
  return `<div class="row">${moves
    .map(
      (to) =>
        `<button class="btn btn-sm ${to === "lost" || to === "suppressed" ? "btn-danger" : "btn-secondary"}"
                 data-action="stage" data-to="${esc(to)}">→ ${esc(stageLabel(to))}</button>`,
    )
    .join("")}</div>`;
}

function manualContactForm(lead) {
  if (!contactFormOpen) {
    return '<button class="btn btn-secondary btn-sm" data-action="toggle-contact">Add a contact manually</button>';
  }
  return `<form id="contact-form" class="notice notice-info" style="margin-top:.5rem">
    <p class="tiny muted" style="margin-top:0">
      Only add an address you found published. The source URL is stored as proof.
    </p>
    <input class="input" type="email" name="email" required placeholder="name@company.com" />
    <div class="form-grid-2 mt-2">
      <input class="input" name="name" placeholder="Name (optional)" />
      <input class="input" name="role" placeholder="Role (optional)" />
    </div>
    <input class="input mt-2" type="url" name="sourceUrl" required
           placeholder="https://company.com/contact (public source)" />
    <div class="row mt-2">
      <button class="btn btn-primary btn-sm" data-action="save-contact">Save contact</button>
      <button type="button" class="btn btn-secondary btn-sm" data-action="toggle-contact">Cancel</button>
    </div>
    <p class="tiny muted" data-contact-message></p>
  </form>`;
}

function render(data) {
  const lead = data.lead;
  const emails = data.emails ?? [];
  const replies = data.replies ?? [];
  const events = data.events ?? [];
  const contacts = data.contacts ?? [];
  const facts = data.facts ?? [];
  const followups = data.followups ?? [];
  const reasons = Array.isArray(data.reasons) ? data.reasons : [];

  const emailBlocks =
    emails.length === 0
      ? '<p class="small muted mt-2">No emails yet. Enrich and score first, then use “Draft”.</p>'
      : `<div class="stack-3 mt-3">${emails
          .map(
            (email) => `<article class="email-block">
              <div class="tiny muted row">
                <span class="mono">step ${esc(email.step)}</span>
                <span style="text-transform:uppercase">variant ${esc(email.version)}</span>
                ${emailStatusBadge(email.status)}
                <span class="ml-auto">to ${esc(email.to_email)}</span>
              </div>
              <h3 class="small bold mt-2">${esc(email.subject)}</h3>
              <pre class="pre">${esc(email.body)}</pre>
              ${
                email.fact
                  ? `<p class="quote"><span class="bold">Fact cited:</span> ${esc(email.fact)}${
                      email.fact_source
                        ? ` — <a href="${esc(email.fact_source)}" target="_blank" rel="noreferrer">source</a>`
                        : ""
                    }</p>`
                  : ""
              }
              ${
                email.error && email.error !== "sending"
                  ? `<p class="tiny mt-2" style="color:var(--bad)">Error: ${esc(email.error)}</p>`
                  : ""
              }
              <p class="tiny faint mt-2">${
                email.sent_at
                  ? `Sent ${esc(shortDate(email.sent_at))}`
                  : `Created ${esc(shortDate(email.created_at))}`
              }</p>
            </article>`,
          )
          .join("")}</div>`;

  const replyBlocks =
    replies.length === 0
      ? '<p class="small muted mt-2">No replies detected yet.</p>'
      : `<ul class="stack-3 mt-3" style="list-style:none;padding:0">${replies
          .map(
            (reply) => `<li class="email-block">
              <div class="row tiny">
                <span class="chip chip-amber">${esc(reply.classification)}</span>
                <span class="faint">${esc(relativeTime(reply.received_at))}</span>
              </div>
              <p class="small mt-2" style="margin-bottom:0">${esc(reply.snippet)}</p>
              ${
                reply.suggested_reply
                  ? `<p class="quote"><span class="bold">Suggested response:</span> ${esc(
                      reply.suggested_reply,
                    )}</p>`
                  : ""
              }
            </li>`,
          )
          .join("")}</ul>`;

  const activity =
    events.length === 0
      ? ""
      : `<ol class="activity">${events
          .map(
            (event) => `<li>
              <span class="time">${esc(relativeTime(event.created_at))}</span>
              <span class="type">${esc(event.type)}</span>
              <span class="payload">${esc(JSON.stringify(event.payload))}</span>
            </li>`,
          )
          .join("")}</ol>`;

  const contactList =
    contacts.length === 0
      ? '<p class="small muted mt-2">No public contacts found. Enrich again, or add one you found yourself.</p>'
      : `<ul class="stack-3 mt-3" style="list-style:none;padding:0">${contacts
          .map((contact) => {
            const verifyClass =
              contact.verify === "valid"
                ? "chip chip-emerald"
                : contact.verify === "invalid"
                  ? "chip chip-rose"
                  : "chip chip-amber";
            const who = [contact.name, contact.role].filter(Boolean).join(" · ");
            return `<li class="tiny">
              <div class="bold">${esc(contact.email)}</div>
              <div class="muted">${esc(who || "No role listed")}</div>
              <div class="row mt-1">
                <span class="${verifyClass}">${esc(contact.verify)}</span>
                <a class="muted" style="text-decoration:underline" href="${esc(
                  contact.email_source_url,
                )}" target="_blank" rel="noreferrer">source</a>
              </div>
            </li>`;
          })
          .join("")}</ul>`;

  const factList =
    facts.length === 0
      ? '<p class="small muted mt-2">No facts stored yet.</p>'
      : `<ul class="stack-3 mt-3" style="list-style:none;padding:0">${facts
          .map(
            (fact) => `<li class="tiny">
              <p style="margin:0;color:var(--text-2)">${esc(fact.fact)}</p>
              <a class="faint" style="text-decoration:underline" href="${esc(
                fact.source_url,
              )}" target="_blank" rel="noreferrer">${esc(fact.source_url)}</a>
            </li>`,
          )
          .join("")}</ul>`;

  const cadence =
    followups.length === 0
      ? '<p class="small muted mt-2">Follow-ups are scheduled when the first email is sent.</p>'
      : `<ul class="stack mt-3" style="list-style:none;padding:0">${followups
          .map(
            (f) => `<li class="tiny row" style="justify-content:space-between">
              <span class="muted">Step ${esc(f.step)} · due ${esc(shortDate(f.due_at))}</span>
              <span class="chip chip-slate">${esc(f.status)}</span>
            </li>`,
          )
          .join("")}</ul>`;

  const reasonList =
    reasons.length === 0
      ? '<p class="small muted mt-2">Not scored yet. Run “Score” to see the reasons.</p>'
      : `<ul class="reason-list">${reasons
          .map(
            (r) => `<li><span class="points">+${esc(r.points)}</span><span>${esc(r.reason)}</span></li>`,
          )
          .join("")}</ul>`;

  root.innerHTML = `
    <div>
      <a class="tiny muted" href="/leads.html">← Back to leads</a>
      <div class="row-between mt-2">
        <div>
          <div class="row">
            <h1>${esc(lead.company_name)}</h1>
            ${stageBadge(lead.stage)}
            ${scoreBadge(lead.fit_score, lead.fit_reasons)}
          </div>
          <p class="small muted mt-1" style="margin-bottom:0">
            <a style="text-decoration:underline" href="${esc(lead.website)}" target="_blank"
               rel="noreferrer">${esc(lead.domain)}</a>
            ${lead.location ? ` · ${esc(lead.location)}` : ""}
            ${lead.industry ? ` · ${esc(lead.industry)}` : ""}
          </p>
          ${lead.summary ? `<p class="small muted mt-2">${esc(lead.summary)}</p>` : ""}
          ${
            lead.source_url
              ? `<p class="tiny faint mt-1" style="margin-bottom:0">Found at
                   <a style="text-decoration:underline" href="${esc(lead.source_url)}"
                      target="_blank" rel="noreferrer">${esc(lead.source_url)}</a></p>`
              : ""
          }
        </div>
        <div class="stack" style="align-items:flex-end">
          <div class="row">
            <button class="btn btn-secondary btn-sm" data-action="enrich">Enrich</button>
            <button class="btn btn-secondary btn-sm" data-action="score">Score</button>
            <button class="btn btn-secondary btn-sm" data-action="draft">Draft</button>
          </div>
          <div data-message class="tiny muted"></div>
          ${stageActions(lead.stage)}
        </div>
      </div>
    </div>

    ${message ? notice(message) : ""}

    <div class="detail-grid">
      <div class="stack-6">
        <section class="card card-pad">
          <div class="row" style="justify-content:space-between">
            <h2>Emails</h2>
            <span class="tiny faint">${emails.length} step(s)</span>
          </div>
          ${emailBlocks}
        </section>

        <section class="card card-pad">
          <h2>Replies</h2>
          ${replyBlocks}
        </section>

        <section class="card card-pad">
          <h2>Activity</h2>
          ${activity}
        </section>
      </div>

      <aside class="stack-6">
        <section class="card card-pad">
          <h2>Why this score</h2>
          ${reasonList}
          ${lead.enriched_at ? `<p class="tiny faint mt-3">Enriched ${esc(shortDate(lead.enriched_at))}</p>` : ""}
        </section>

        <section class="card card-pad">
          <h2>Contacts</h2>
          ${contactList}
          <div class="mt-3">${manualContactForm(lead)}</div>
        </section>

        <section class="card card-pad">
          <h2>Research facts</h2>
          ${factList}
        </section>

        <section class="card card-pad">
          <h2>Cadence</h2>
          ${cadence}
        </section>

        <section class="card card-pad">
          <h2>Call prep</h2>
          <p class="tiny muted mt-1">
            A one-page brief for a discovery call, built only from the facts above.
          </p>
          <div class="mt-2">
            <button class="btn btn-secondary btn-sm" data-action="prep">Generate call prep</button>
            <div data-prep class="mt-3 small"></div>
          </div>
        </section>
      </aside>
    </div>`;

  const form = root.querySelector("#contact-form");
  if (form) {
    form.addEventListener("submit", (event) => event.preventDefault());
  }
}

async function load() {
  if (!id) {
    root.innerHTML = '<p class="notice notice-error">This page needs a lead id.</p>';
    return;
  }
  try {
    render(await api(`/api/leads/${encodeURIComponent(id)}`));
  } catch (e) {
    root.innerHTML = notice(e.message);
  }
}

function showError(text) {
  const node = root.querySelector("[data-message]");
  if (node) node.textContent = text;
  else root.insertAdjacentHTML("afterbegin", notice(text));
}

function prepHtml(prep) {
  const list = (items) =>
    Array.isArray(items) && items.length
      ? `<ul class="small" style="margin:.25rem 0 0;padding-left:1.25rem;color:var(--text-2)">${items
          .map((item) => `<li>${esc(item)}</li>`)
          .join("")}</ul>`
      : "";
  const objections = Array.isArray(prep.likely_objections)
    ? prep.likely_objections
        .map(
          (o) => `<div class="obj">
            <div class="obj-title">${esc(o.objection)}</div>
            <div class="obj-body">${esc(o.honest_response)}</div>
          </div>`,
        )
        .join("")
    : "";

  return `
    ${prep.summary ? `<p class="small" style="line-height:1.6">${esc(prep.summary)}</p>` : ""}
    ${prep.likely_needs?.length ? `<h3 class="tiny bold mt-3" style="text-transform:uppercase;letter-spacing:.05em;color:var(--text-3)">Likely needs</h3>${list(prep.likely_needs)}` : ""}
    ${objections ? `<h3 class="tiny bold mt-3" style="text-transform:uppercase;letter-spacing:.05em;color:var(--text-3)">Objections and honest responses</h3>${objections}` : ""}
    ${prep.questions_to_ask?.length ? `<h3 class="tiny bold mt-3" style="text-transform:uppercase;letter-spacing:.05em;color:var(--text-3)">Questions to ask</h3>${list(prep.questions_to_ask)}` : ""}`;
}

root.addEventListener("click", async (event) => {
  const button = event.target.closest("[data-action]");
  if (!button) return;
  const action = button.dataset.action;

  if (action === "toggle-contact") {
    contactFormOpen = !contactFormOpen;
    const current = await api(`/api/leads/${encodeURIComponent(id)}`);
    render(current);
    return;
  }

  if (action === "save-contact") {
    const form = root.querySelector("#contact-form");
    const data = Object.fromEntries(new FormData(form).entries());
    const node = form.querySelector("[data-contact-message]");
    button.disabled = true;
    try {
      const result = await api(`/api/leads/${encodeURIComponent(id)}/contacts`, {
        method: "POST",
        body: data,
      });
      contactFormOpen = false;
      message = `Contact added (${result.verify})`;
      await load();
    } catch (e) {
      if (node) node.textContent = e.message;
      button.disabled = false;
    }
    return;
  }

  if (action === "stage") {
    const to = button.dataset.to;
    button.disabled = true;
    try {
      await api(`/api/leads/${encodeURIComponent(id)}/stage`, {
        method: "PATCH",
        body: { to },
      });
      message = `Moved to ${stageLabel(to)}`;
      await load();
    } catch (e) {
      showError(e.message);
      button.disabled = false;
    }
    return;
  }

  if (action === "prep") {
    const target = root.querySelector("[data-prep]");
    button.disabled = true;
    button.textContent = "Preparing…";
    target.innerHTML = "";
    try {
      const prep = await api(`/api/leads/${encodeURIComponent(id)}/callprep`, {
        method: "POST",
      });
      target.innerHTML = prepHtml(prep);
    } catch (e) {
      target.innerHTML = notice(e.message);
    } finally {
      button.disabled = false;
      button.textContent = "Regenerate call prep";
    }
    return;
  }

  if (["enrich", "score", "draft"].includes(action)) {
    const label = { enrich: "Enriching…", score: "Scoring…", draft: "Drafting…" }[action];
    const original = button.textContent;
    button.disabled = true;
    button.textContent = label;
    try {
      const data = await api(`/api/leads/${encodeURIComponent(id)}/${action}`, {
        method: "POST",
        body: action === "draft" ? { step: 0, version: "A" } : {},
      });
      message =
        action === "enrich"
          ? `+${data.emailsAdded} contacts, +${data.factsAdded} facts`
          : action === "score"
            ? `Score ${data.score}`
            : "Draft created";
      await load();
    } catch (e) {
      showError(e.message);
      button.disabled = false;
      button.textContent = original;
    }
  }
});

load();
};

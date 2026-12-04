import { api } from "./api.js?v=20261204e";
import { renderFooter, renderNav } from "./nav.js?v=20261204e";
import { emailStatusBadge, esc, notice, setChildren } from "./util.js?v=20261204e";

window.PageModules = window.PageModules || {};

window.PageModules.review = function initReview(root) {
  renderNav();
  renderFooter();

  const box = root.querySelector("#emails");
  if (!box) return;
  const drafts = new Map();

  function card(email) {
    const draft = drafts.get(email.id);
    const subject = draft ? draft.subject : email.subject;
    const body = draft ? draft.body : email.body;
    const dirty = draft
      ? draft.subject !== email.subject || draft.body !== email.body
      : false;

    return `<article class="card card-pad">
      <header class="row tiny muted">
        <a class="bold" href="/lead.html?id=${encodeURIComponent(email.lead_id)}">${esc(
          email.company_name,
        )}</a>
        <span>·</span>
        <span>${esc(email.to_email)}</span>
        ${email.contact_role ? `<span class="faint">(${esc(email.contact_role)})</span>` : ""}
        <span class="ml-auto row">
          <span class="mono">step ${esc(email.step)}</span>
          <span style="text-transform:uppercase">variant ${esc(email.version)}</span>
          ${emailStatusBadge(email.status)}
        </span>
      </header>

      <p class="quote">
        <span class="bold">Fact used:</span> ${esc(email.fact ?? "No fact recorded")}
        ${
          email.source_url
            ? `<a style="text-decoration:underline" href="${esc(email.source_url)}"
                  target="_blank" rel="noreferrer">source</a>`
            : ""
        }
      </p>

      <div class="stack mt-3">
        <input class="input" data-subject="${esc(email.id)}" value="${esc(subject)}"
               aria-label="Subject" />
        <textarea class="input" data-body="${esc(email.id)}" rows="12"
                  aria-label="Email body">${esc(body)}</textarea>
      </div>

      ${
        email.error && email.error !== "sending"
          ? `<p class="notice notice-error" style="margin-top:.5rem">Last send failed: ${esc(
              email.error,
            )}</p>`
          : ""
      }

      <div class="row mt-3">
        <button class="btn btn-secondary btn-sm" data-action="edit" data-id="${esc(email.id)}"
                ${dirty ? "" : "disabled"}>Save edits</button>
        <button class="btn btn-primary btn-sm" data-action="approve" data-id="${esc(email.id)}"
                ${email.status === "approved" ? "disabled" : ""}>Approve</button>
        <button class="btn btn-danger btn-sm" data-action="reject" data-id="${esc(email.id)}">Reject</button>
        ${
          email.status === "approved"
            ? `<button class="btn btn-primary btn-sm" data-action="send" data-id="${esc(
                email.id,
              )}">Send</button>`
            : ""
        }
        <span class="tiny faint">
          The send gate checks suppression, verification, cap, cooldown and demo mode.
        </span>
      </div>
      <p class="tiny muted mt-2" data-msg="${esc(email.id)}"></p>
    </article>`;
  }

  async function load() {
    box.innerHTML = '<p class="small muted">Loading…</p>';
    try {
      const data = await api("/api/emails");
      const emails = data.emails ?? [];
      drafts.clear();
      emails.forEach((email) =>
        drafts.set(email.id, { subject: email.subject, body: email.body }),
      );

      box.innerHTML =
        emails.length === 0
          ? `<div class="card card-pad" style="text-align:center">
               <p class="small muted">Nothing waiting. Create a draft from a
                 <a class="bold" href="/leads.html">lead</a> after enriching it.</p>
             </div>`
          : `<div class="stack-4">${emails.map(card).join("")}</div>`;
    } catch (e) {
      box.innerHTML = notice(e.message);
    }
  }

  box.addEventListener("input", (event) => {
    const id = event.target.dataset.subject || event.target.dataset.body;
    if (!id) return;
    const draft = drafts.get(id);
    if (!draft) return;
    if (event.target.dataset.subject) draft.subject = event.target.value;
    if (event.target.dataset.body) draft.body = event.target.value;
  });

  box.addEventListener("click", async (event) => {
    const button = event.target.closest("button[data-action]");
    if (!button) return;
    const id = button.dataset.id;
    const action = button.dataset.action;
    const messageNode = box.querySelector(`[data-msg="${id}"]`);
    const draft = drafts.get(id);

    button.disabled = true;
    if (messageNode) messageNode.textContent = "";

    try {
      if (action === "edit") {
        await api(`/api/emails/${encodeURIComponent(id)}`, {
          method: "PATCH",
          body: { action: "edit", subject: draft.subject, body: draft.body },
        });
      } else if (action === "approve") {
        await api(`/api/emails/${encodeURIComponent(id)}`, {
          method: "PATCH",
          body: { action: "approve" },
        });
      } else if (action === "reject") {
        await api(`/api/emails/${encodeURIComponent(id)}`, {
          method: "PATCH",
          body: { action: "reject" },
        });
      } else if (action === "send") {
        await api(`/api/emails/${encodeURIComponent(id)}/send`, { method: "POST" });
      }
      await load();
    } catch (e) {
      if (messageNode) messageNode.textContent = e.message;
      button.disabled = false;
    }
  });

  async function demoNote() {
    try {
      const status = await api("/api/status");
      if (status.demoMode) {
        setChildren(
          "demo-note",
          `<p class="notice notice-warn">Demo mode: sends are only allowed to addresses in
             <code>TEST_ALLOWLIST</code>. Real addresses will be blocked with
             <code>demo_mode_block</code>.</p>`,
          root,
        );
      }
    } catch {
      // The warning is a convenience only.
    }
  }

  demoNote();
  load();
};

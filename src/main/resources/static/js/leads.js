import { api, query } from "./api.js?v=20261204e";
import { renderFooter, renderNav } from "./nav.js?v=20261204e";
import {
  esc,
  factCount,
  notice,
  scoreBadge,
  stageBadge,
  stageLabel,
} from "./util.js?v=20261204e";

window.PageModules = window.PageModules || {};

window.PageModules.leads = function initLeads(root) {
  renderNav();
  renderFooter();

  const stageSelect = root.querySelector("#stage");
  const minScoreSelect = root.querySelector("#minScore");
  const filterForm = root.querySelector("#filter-form");
  const leadsBox = root.querySelector("#leads");
  const summary = root.querySelector("#lead-summary");
  if (!filterForm || !leadsBox) return;

  const params = new URLSearchParams(window.location.search);
  const stageParam = params.get("stage") || "";
  const minScoreParam = params.get("minScore") || "0";
  stageSelect.value = stageParam;
  minScoreSelect.value = minScoreParam;

  filterForm.addEventListener("submit", (event) => {
    event.preventDefault();
    const search = new URLSearchParams();
    if (stageSelect.value) search.set("stage", stageSelect.value);
    if (minScoreSelect.value !== "0") search.set("minScore", minScoreSelect.value);
    const text = search.toString();
    const url = `/leads.html${text ? `?${text}` : ""}`;
    if (window.OutreachRouter && typeof window.OutreachRouter.navigate === "function") {
      window.OutreachRouter.navigate(url);
    } else {
      window.location.href = url;
    }
  });

  function row(lead) {
    const contact =
      lead.contact_count > 0
        ? `<span class="muted">${esc(lead.contact_count)} found${
            lead.contact_verify === "role_based"
              ? ' <span class="tiny" style="color:var(--warn)">(role inbox)</span>'
              : ""
          }</span>`
        : '<span class="faint">None yet</span>';
    const drafts =
      lead.pending_drafts > 0
        ? `<div class="mt-1"><a class="tiny bold" style="color:var(--info)" href="/review.html">${
            lead.pending_drafts
          } awaiting review</a></div>`
        : "";

    return `<tr>
      <td>
        <a class="bold" href="/lead.html?id=${encodeURIComponent(lead.id)}">${esc(lead.company_name)}</a>
        <div class="tiny muted mt-1">${esc(lead.domain)}${
          lead.location ? ` · ${esc(lead.location)}` : ""
        }</div>
      </td>
      <td>${stageBadge(lead.stage)}</td>
      <td>${scoreBadge(lead.fit_score, lead.fit_reasons)}</td>
      <td class="tiny">${contact}${drafts}</td>
      <td>${factCount(lead.fact_count)}</td>
      <td class="text-right">
        <div class="row" style="justify-content:flex-end">
          <button class="btn btn-secondary btn-sm" data-action="enrich" data-id="${esc(lead.id)}">Enrich</button>
          <button class="btn btn-secondary btn-sm" data-action="score" data-id="${esc(lead.id)}">Score</button>
          <button class="btn btn-secondary btn-sm" data-action="draft" data-id="${esc(lead.id)}">Draft</button>
        </div>
        <div class="tiny muted mt-1" data-message="${esc(lead.id)}"></div>
      </td>
    </tr>`;
  }

  async function load() {
    leadsBox.innerHTML = '<p class="small muted">Loading…</p>';
    try {
      const data = await api(
        `/api/leads${query({ stage: stageParam, minScore: minScoreParam })}`,
      );
      summary.textContent =
        `${data.count} lead${data.count === 1 ? "" : "s"}` +
        (stageParam ? ` in ${stageLabel(stageParam)}` : "") +
        (minScoreParam !== "0" ? ` with score ≥ ${minScoreParam}` : "") +
        ".";

      if (data.leads.length === 0) {
        leadsBox.innerHTML = `<div class="card card-pad" style="text-align:center">
          <p class="small muted">No leads match. <a class="bold" href="/index.html">Run a search</a> to create a campaign.</p>
        </div>`;
        return;
      }

      leadsBox.innerHTML = `<div class="table-wrap">
        <table>
          <thead><tr>
            <th>Company</th><th>Stage</th><th>Score</th><th>Contact</th>
            <th>Research</th><th class="text-right">Actions</th>
          </tr></thead>
          <tbody>${data.leads.map(row).join("")}</tbody>
        </table>
      </div>`;
    } catch (e) {
      leadsBox.innerHTML = notice(e.message);
    }
  }

  leadsBox.addEventListener("click", async (event) => {
    const button = event.target.closest("button[data-action]");
    if (!button) return;
    const id = button.dataset.id;
    const action = button.dataset.action;
    const messageNode = leadsBox.querySelector(`[data-message="${id}"]`);

    const original = button.textContent;
    button.disabled = true;
    button.textContent =
      action === "enrich" ? "Enriching…" : action === "score" ? "Scoring…" : "Drafting…";
    if (messageNode) messageNode.textContent = "";

    try {
      const data = await api(`/api/leads/${encodeURIComponent(id)}/${action}`, {
        method: "POST",
        body: action === "draft" ? { step: 0, version: "A" } : {},
      });
      let message = "Draft created";
      if (action === "enrich") {
        message = `+${data.emailsAdded} contacts, +${data.factsAdded} facts`;
      } else if (action === "score") {
        message = `Score ${data.score}`;
      }
      if (messageNode) messageNode.textContent = message;
      await load();
    } catch (e) {
      if (messageNode) messageNode.textContent = e.message;
      button.disabled = false;
      button.textContent = original;
    }
  });

  load();
};

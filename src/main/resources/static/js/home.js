import { api } from "./api.js?v=20261204e";
import { renderFooter, renderNav } from "./nav.js?v=20261204e";
import { esc } from "./util.js?v=20261204e";

window.PageModules = window.PageModules || {};

window.PageModules.index = function initHome(root) {
  renderNav();
  renderFooter();

  const chips = root.querySelector("#chips");
  if (!chips) return;

  async function loadSummary() {
    try {
      const analytics = await api("/api/analytics");
      const totals = analytics.totals ?? {};
      chips.innerHTML = `
        <a class="status-pill" href="/review.html">${esc(totals.drafts ?? 0)} awaiting review</a>
        <a class="status-pill" href="/pipeline.html">${esc(totals.leads ?? 0)} leads in pipeline</a>
        <a class="status-pill" href="/analytics.html">${esc(totals.replies ?? 0)} replies tracked</a>`;
    } catch {
      // The hero simply renders without counters if the API is unavailable.
    }
  }

  loadSummary();
};

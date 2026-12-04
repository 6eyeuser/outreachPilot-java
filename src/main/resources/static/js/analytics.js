import { api } from "./api.js?v=20261204e";
import { renderFooter, renderNav } from "./nav.js?v=20261204e";
import { esc, notice, pct, setChildren, stageLabel } from "./util.js?v=20261204e";

const STAGES = ["new", "contacted", "replied", "meeting", "won", "lost", "suppressed"];

function kpi(label, value) {
  return `<div class="kpi">
    <div class="kpi-label">${esc(label)}</div>
    <div class="kpi-value">${esc(value)}</div>
  </div>`;
}

function rateBar(label, part, whole, hint) {
  const ratio = whole ? part / whole : 0;
  return `<div>
    <div class="row" style="justify-content:space-between">
      <span class="tiny bold" style="color:var(--text-2)">${esc(label)}</span>
      <span class="mono small">${whole ? esc(pct(part, whole)) : "—"}</span>
    </div>
    <span class="bar-track mt-2">
      <span class="bar-fill bar-fill-green" style="width:${Math.min(100, ratio * 100)}%"></span>
    </span>
    <p class="tiny faint mt-1" style="margin-bottom:0">${esc(hint)}</p>
  </div>`;
}

function table(headers, rows, smallNote) {
  return `<div class="stack">
    <table>
      <thead><tr>${headers
        .map((h, i) =>
          i === 0
            ? `<th class="num" style="text-align:left">${esc(h)}</th>`
            : `<th class="num">${esc(h)}</th>`,
        )
        .join("")}</tr></thead>
      <tbody>${rows.join("")}</tbody>
    </table>
    ${smallNote ? `<p class="tiny faint" style="margin:0;padding:0 .5rem">${esc(smallNote)}</p>` : ""}
  </div>`;
}

window.PageModules = window.PageModules || {};

window.PageModules.analytics = function initAnalytics(root) {
  renderNav();
  renderFooter();

  if (!root.querySelector("#kpis")) return;

  const set = (id, html) => setChildren(id, html, root);

  async function load() {
    try {
      const data = await api("/api/analytics");
      const totals = data.totals;

      root.querySelector("#note").textContent = data.note;

      set(
        "kpis",
        kpi("Leads", totals.leads) +
          kpi("First emails sent", totals.sent) +
          kpi("Replies", totals.replies) +
          kpi("Meetings / won", totals.meetings) +
          kpi("Suppressed", totals.suppressed),
      );

      const smallSample = totals.sent > 0 && totals.sent < 20;
      set(
        "rates",
        `<div class="row-between">
           <h2>Rates</h2>
           ${
             smallSample
               ? `<span class="chip chip-amber">Small sample (${esc(totals.sent)} sends) — treat these as directional only</span>`
               : ""
           }
         </div>
         <div class="grid-2 mt-4">
           ${rateBar("Reply rate", totals.replies, totals.sent, "Replies ÷ first emails sent")}
           ${rateBar("Meeting rate", totals.meetings, totals.sent, "Meetings or wins ÷ first emails sent")}
         </div>`,
      );

      const funnelMap = new Map((data.funnel ?? []).map((f) => [f.stage, f.n]));
      const maxFunnel = Math.max(1, ...(data.funnel ?? []).map((f) => f.n));
      set(
        "funnel",
        `<h2>Funnel</h2>
         <div class="stack-3 mt-3">
           ${STAGES.map((stage) => {
             const n = funnelMap.get(stage) ?? 0;
             return `<div class="funnel">
               <span class="funnel-label">${esc(stageLabel(stage))}</span>
               <span class="bar-track"><span class="bar-fill" style="width:${(n / maxFunnel) * 100}%"></span></span>
               <span class="funnel-value">${esc(n)}</span>
             </div>`;
           }).join("")}
         </div>`,
      );

      const industryRows = (data.byIndustry ?? []).map(
        (row) => `<tr>
          <td>${esc(row.industry)}</td>
          <td class="num">${esc(row.sent)}</td>
          <td class="num">${esc(row.replied)}</td>
          <td class="num">${row.sent ? esc(pct(row.replied, row.sent)) : "—"}</td>
        </tr>`,
      );
      set(
        "by-industry",
        `<h2 style="padding:1.25rem 1.25rem 0">By industry</h2>
         <div style="padding:.75rem 1.25rem 1.25rem">
           ${table(["Industry", "Sent", "Replied", "Reply rate"], industryRows)}
         </div>`,
      );

      const versionRows =
        (data.byVersion ?? []).length === 0
          ? ['<tr><td colspan="4" class="tiny faint">No first emails sent yet.</td></tr>']
          : (data.byVersion ?? []).map(
              (row) => `<tr>
                <td class="mono tiny">${esc(row.version)}</td>
                <td class="num">${esc(row.sent)}</td>
                <td class="num">${esc(row.replied)}</td>
                <td class="num">${row.sent ? esc(pct(row.replied, row.sent)) : "—"}</td>
              </tr>`,
            );
      set(
        "by-version",
        `<h2 style="padding:1.25rem 1.25rem 0">Message variant (A/B)</h2>
         <div style="padding:.75rem 1.25rem 1.25rem">
           ${table(
             ["Variant", "Sent", "Replied", "Reply rate"],
             versionRows,
             "Variants are assigned in code; there is no claim of significance at this volume.",
           )}
         </div>`,
      );

      const scoreRows =
        (data.byScore ?? []).length === 0
          ? ['<tr><td colspan="4" class="tiny faint">No scored leads yet.</td></tr>']
          : (data.byScore ?? []).map(
              (row) => `<tr>
                <td class="mono tiny">${esc(row.bucket)}–${esc(row.bucket + 19)}</td>
                <td class="num">${esc(row.leads)}</td>
                <td class="num">${esc(row.engaged)}</td>
                <td class="num">${row.leads ? esc(pct(row.engaged, row.leads)) : "—"}</td>
              </tr>`,
            );
      set(
        "by-score",
        `<h2 style="padding:1.25rem 1.25rem 0">Score bucket vs engagement</h2>
         <div style="padding:.75rem 1.25rem 1.25rem">
           ${table(
             ["Fit score", "Leads", "Replied / meeting / won", "Engaged"],
             scoreRows,
             "If higher-scored leads do not engage more, the scoring rules need tuning. These rules are heuristics, not a trained model.",
           )}
         </div>`,
      );
    } catch (e) {
      root.querySelector("#kpis").innerHTML = notice(e.message);
    }
  }

  load();
};

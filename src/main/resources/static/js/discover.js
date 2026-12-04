import { api, query } from "./api.js?v=20261204e";
import { renderFooter, renderNav } from "./nav.js?v=20261204e";
import { esc, label } from "./util.js?v=20261204e";

const INDUSTRY_PRESETS = [
  "Fintech startups",
  "B2B SaaS",
  "AI & Robotics",
  "IT Services & GCCs",
  "Engineering Colleges",
];

const LOCATION_PRESETS = ["Bangalore", "Mumbai", "Hyderabad", "Pune", "Delhi NCR"];

const LEAD_TYPES = [
  {
    value: "hiring_partner",
    title: "Hiring Partner",
    desc: "Product startups & SaaS companies hiring engineers",
  },
  {
    value: "corporate_training",
    title: "Corporate Training",
    desc: "IT services, GCCs & fintechs with large engineering teams",
  },
  {
    value: "college",
    title: "College Tie-up",
    desc: "Engineering colleges & campus placement cells",
  },
];

window.PageModules = window.PageModules || {};

window.PageModules.discover = function initDiscover(root) {
  renderNav();
  renderFooter();

  const form = root.querySelector("#discover-form");
  if (!form) return;

  const industryInput = root.querySelector("#industry");
  const locationInput = root.querySelector("#location");
  const cardsHost = root.querySelector("#leadtype-cards");
  const results = root.querySelector("#discover-results");
  const submit = root.querySelector("#discover-submit");
  const submitLabel = root.querySelector("#submit-label");
  const spinner = root.querySelector("#submit-spinner");
  const formError = root.querySelector("#form-error");

  let leadType = "hiring_partner";

  /* -------------------------------------------------------------- presets */
  function presetRow(host, values, target) {
    if (!host) return;
    host.innerHTML = values
      .map(
        (value) =>
          `<button type="button" class="preset-chip" data-value="${esc(value)}">${esc(value)}</button>`,
      )
      .join("");
    host.addEventListener("click", (event) => {
      const chip = event.target.closest(".preset-chip");
      if (!chip) return;
      target.value = chip.dataset.value;
      target.focus();
    });
  }

  presetRow(root.querySelector("#industry-presets"), INDUSTRY_PRESETS, industryInput);
  presetRow(root.querySelector("#location-presets"), LOCATION_PRESETS, locationInput);

  /* ----------------------------------------------------------- lead types */
  function renderLeadTypes() {
    cardsHost.innerHTML = LEAD_TYPES.map(
      (type) => `
        <button type="button" class="leadtype-card" role="radio"
                aria-checked="${type.value === leadType}" data-value="${type.value}">
          <span class="lt-head"><span class="lt-dot"></span>${esc(type.title)}</span>
          <span class="lt-desc">${esc(type.desc)}</span>
        </button>`,
    ).join("");
  }

  function selectLeadType(value) {
    if (!LEAD_TYPES.some((type) => type.value === value)) return;
    leadType = value;
    cardsHost.querySelectorAll(".leadtype-card").forEach((card) => {
      card.setAttribute("aria-checked", String(card.dataset.value === value));
    });
  }

  renderLeadTypes();
  cardsHost.addEventListener("click", (event) => {
    const card = event.target.closest(".leadtype-card");
    if (card) selectLeadType(card.dataset.value);
  });
  cardsHost.addEventListener("keydown", (event) => {
    if (event.key !== "ArrowRight" && event.key !== "ArrowLeft") return;
    const cards = [...cardsHost.querySelectorAll(".leadtype-card")];
    const index = cards.findIndex((card) => card.getAttribute("aria-checked") === "true");
    const next = (index + (event.key === "ArrowRight" ? 1 : -1) + cards.length) % cards.length;
    event.preventDefault();
    selectLeadType(cards[next].dataset.value);
    cards[next].focus();
  });

  /* -------------------------------------------------------------- states */
  function setBusy(busy) {
    submit.disabled = busy;
    submitLabel.textContent = busy ? "Searching public web..." : "Find leads";
    spinner.hidden = !busy;
  }

  function idleState(leadCount) {
    results.innerHTML = `
      <div class="results-head">
        <h2 class="results-title">How discovery works</h2>
        <span class="chip chip-slate">Public web</span>
      </div>
      <ol class="discover-steps">
        <li>
          <span class="step-idx">01</span>
          <div>
            <strong>Search &amp; normalize</strong>
            <p>Queries public web results and extracts clean root domains.</p>
          </div>
        </li>
        <li>
          <span class="step-idx">02</span>
          <div>
            <strong>Filter &amp; deduplicate</strong>
            <p>Drops social networks and directories, then skips domains already in your database.</p>
          </div>
        </li>
        <li>
          <span class="step-idx">03</span>
          <div>
            <strong>Ready for enrichment</strong>
            <p>New leads land in stage <span class="mono">new</span>, ready to enrich, score and draft.</p>
          </div>
        </li>
      </ol>
      <div class="discover-counter">
        <a class="status-pill" href="/leads.html">${esc(leadCount)} leads currently in pipeline</a>
        <a class="tiny muted" href="/leads.html?stage=new">View new leads →</a>
      </div>`;
  }

  function loadingState() {
    results.innerHTML = `
      <div class="results-head">
        <h2 class="results-title">Searching…</h2>
        <span class="chip chip-sky">Live</span>
      </div>
      <p class="result-status">Querying search API and deduplicating domains…</p>
      <div class="result-list" aria-hidden="true">
        ${Array.from({ length: 4 }, () => '<span class="skeleton-row"></span>').join("")}
      </div>`;
  }

  function successState(result, newLeads) {
    const { found, added, duplicates, mode } = result;
    const noNew = added === 0 && duplicates > 0;
    const rows = newLeads
      .slice(0, 5)
      .map(
        (lead) => `
          <li>
            <a class="bold" href="/lead.html?id=${encodeURIComponent(lead.id)}">${esc(lead.company_name)}</a>
            <span class="domain">${esc(lead.domain)}</span>
            <span class="chip chip-slate ml-auto">${esc(label(lead.industry))}</span>
          </li>`,
      )
      .join("");

    results.innerHTML = `
      <div class="results-head">
        <h2 class="results-title">Discovery complete</h2>
        <span class="chip ${mode === "live" ? "chip-emerald" : "chip-amber"}">
          ${mode === "live" ? "Live search" : "Demo dataset"}
        </span>
      </div>
      <div class="metric-row">
        <div class="metric-tile">
          <div class="metric-label">Found</div>
          <div class="metric-value">${esc(found)}</div>
        </div>
        <div class="metric-tile is-new">
          <div class="metric-label">New added</div>
          <div class="metric-value">${esc(added)}</div>
        </div>
        <div class="metric-tile">
          <div class="metric-label">Duplicates</div>
          <div class="metric-value muted">${esc(duplicates)}</div>
        </div>
      </div>
      ${
        noNew
          ? '<p class="result-status">All discovered domains are already in your pipeline.</p>'
          : added > 0
            ? `<ul class="result-list">${rows}</ul>`
            : '<p class="result-status">No companies matched this search. Try a broader industry or another location.</p>'
      }
      <div class="result-actions">
        <a class="pill-btn" href="/leads.html?stage=new">Review &amp; enrich new leads</a>
        <a class="pill-btn pill-btn-ghost" href="/pipeline.html">Open Pipeline</a>
      </div>`;
  }

  function errorState(message) {
    results.innerHTML = `
      <div class="results-head">
        <h2 class="results-title">Search failed</h2>
        <span class="chip chip-rose">Error</span>
      </div>
      <p class="result-error mt-3">${esc(message)}</p>
      <div class="result-actions">
        <button class="pill-btn-ghost pill-btn" id="retry-search" type="button">Try again</button>
      </div>`;
    const retry = root.querySelector("#retry-search");
    if (retry) retry.addEventListener("click", () => form.requestSubmit());
  }

  async function leadCount() {
    try {
      const data = await api(`/api/leads${query({ minScore: 0 })}`);
      return Array.isArray(data.leads) ? data.leads.length : 0;
    } catch {
      return 0;
    }
  }

  async function loadIdle() {
    idleState(await leadCount());
  }

  /* -------------------------------------------------------------- submit */
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    formError.innerHTML = "";

    const industry = industryInput.value.trim();
    if (industry.length < 2) {
      formError.innerHTML =
        '<p class="notice notice-error">Enter an industry of at least 2 characters.</p>';
      industryInput.focus();
      return;
    }

    setBusy(true);
    loadingState();

    try {
      const result = await api("/api/campaigns", {
        method: "POST",
        body: { industry, location: locationInput.value.trim(), leadType },
      });

      let newLeads = [];
      if (result.added > 0) {
        try {
          const data = await api(`/api/leads${query({ stage: "new", minScore: 0 })}`);
          newLeads = Array.isArray(data.leads) ? data.leads : [];
        } catch {
          newLeads = [];
        }
      }
      successState(result, newLeads);
    } catch (error) {
      errorState(error.message);
    } finally {
      setBusy(false);
    }
  });

  /* ---------------------------------------------------------- url prefill */
  const params = new URLSearchParams(window.location.search);
  if (params.get("industry")) industryInput.value = params.get("industry");
  if (params.get("location")) locationInput.value = params.get("location");
  if (params.get("leadType")) selectLeadType(params.get("leadType"));

  loadIdle();
};

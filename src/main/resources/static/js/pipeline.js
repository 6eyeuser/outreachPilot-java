import { api } from "./api.js?v=20261204e";
import { renderFooter, renderNav } from "./nav.js?v=20261204e";
import { esc, notice, setChildren, stageLabel } from "./util.js?v=20261204e";

const COLUMNS = ["new", "contacted", "replied", "meeting", "won", "lost"];

/** Mirrors the backend state machine in Stage.java so the menu never offers a 409. */
const ALLOWED_TRANSITIONS = {
  new: ["contacted", "lost", "suppressed"],
  contacted: ["replied", "lost", "suppressed"],
  replied: ["meeting", "lost", "suppressed", "contacted"],
  meeting: ["won", "lost", "suppressed"],
  won: [],
  lost: ["contacted"],
  suppressed: [],
};

const HAPPY_PATH = ["new", "contacted", "replied", "meeting", "won"];

window.PageModules = window.PageModules || {};

window.PageModules.pipeline = function initPipeline(root, ctx) {
  renderNav();
  renderFooter();

  const board = root.querySelector("#board");
  const toast = root.querySelector("#toast");
  if (!board || !toast) return;

  let cards = [];
  let dragId = null;
  let toastTimer = null;

  // A soft navigation away must not leave a timer writing into a detached toast.
  if (ctx && ctx.signal) {
    ctx.signal.addEventListener(
      "abort",
      () => {
        clearTimeout(toastTimer);
      },
      { once: true },
    );
  }

  function showToast(text) {
    toast.innerHTML = `<div class="toast">${esc(text)}
      <button data-dismiss type="button" aria-label="Dismiss">✕</button></div>`;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => {
      toast.innerHTML = "";
    }, 4000);
  }

  /** Turns `replied → won` into "move to Meeting first", with the path in between. */
  function explainMove(from, to) {
    const start = HAPPY_PATH.indexOf(from);
    const end = HAPPY_PATH.indexOf(to);
    const between = start >= 0 && end > start ? HAPPY_PATH.slice(start + 1, end) : [];
    if (between.length) {
      return `Move this lead to ${between.map(stageLabel).join(", then ")} before ${
        stageLabel(to)
      } — ${stageLabel(from)} → ${stageLabel(to)} is blocked by the state machine.`;
    }
    return `A lead cannot move from ${stageLabel(from)} to ${stageLabel(to)} — the state machine refused it.`;
  }

  toast.addEventListener("click", (event) => {
    if (event.target.closest("[data-dismiss]")) {
      clearTimeout(toastTimer);
      toast.innerHTML = "";
    }
  });

  function card(card) {
    return `<article class="lead-card ${dragId === card.id ? "dragging" : ""}"
                     draggable="true" data-id="${esc(card.id)}">
      <a href="/lead.html?id=${encodeURIComponent(card.id)}">${esc(card.company_name)}</a>
      <div class="domain">${esc(card.domain)}</div>
      <div class="meta">
        <span>${card.fit_score === null ? "—" : `${esc(card.fit_score)}/100`}</span>
        ${card.industry ? `<span style="text-transform:uppercase">${esc(card.industry)}</span>` : ""}
      </div>
      ${
        ALLOWED_TRANSITIONS[card.stage].length === 0
          ? '<p class="tiny faint">Terminal stage — no moves left</p>'
          : `<select aria-label="Move ${esc(card.company_name)}" data-move="${esc(card.id)}">
               <option value="">Move to…</option>
               ${ALLOWED_TRANSITIONS[card.stage]
                 .map((s) => `<option value="${s}">${esc(stageLabel(s))}</option>`)
                 .join("")}
             </select>`
      }
    </article>`;
  }

  function render() {
    board.innerHTML = `<div class="board">${COLUMNS.map((stage) => {
      const items = cards.filter((c) => c.stage === stage);
      return `<section class="column" data-column="${stage}">
        <header class="column-head">
          <h2>${esc(stageLabel(stage))}</h2>
          <span class="count">${items.length}</span>
        </header>
        <div class="stack">
          ${
            items.length === 0
              ? '<p class="empty-slot">Empty</p>'
              : items.map(card).join("")
          }
        </div>
      </section>`;
    }).join("")}</div>`;
  }

  async function load() {
    try {
      // One request feeds both the board and the suppressed strip.
      const data = await api("/api/leads");
      const all = data.leads ?? [];
      cards = all.filter((c) => c.stage !== "suppressed");
      render();

      const suppressed = all.filter((c) => c.stage === "suppressed");
      setChildren(
        "suppressed",
        suppressed.length === 0
          ? ""
          : `<section class="card card-pad-sm">
               <h2 class="tiny bold" style="text-transform:uppercase;letter-spacing:.05em;color:var(--text-3)">
                 Suppressed (terminal)
               </h2>
               <ul class="row mt-2" style="list-style:none;padding:0">
                 ${suppressed
                   .map((s) => `<li class="chip chip-zinc">${esc(s.company_name)}</li>`)
                   .join("")}
               </ul>
             </section>`,
        root,
      );
    } catch (e) {
      board.innerHTML = notice(e.message);
    }
  }

  async function move(id, to) {
    const current = cards.find((c) => c.id === id);
    if (!current || current.stage === to) return;
    try {
      await api(`/api/leads/${encodeURIComponent(id)}/stage`, {
        method: "PATCH",
        body: { to },
      });
      await load();
    } catch (e) {
      // A drag can still aim at a skipped stage: explain the 409 and snap the card back.
      const refused = String(e.message ?? "").includes("illegal_transition");
      showToast(refused ? explainMove(current.stage, to) : e.message);
      await load();
    }
  }

  board.addEventListener("dragstart", (event) => {
    const article = event.target.closest(".lead-card");
    if (!article) return;
    dragId = article.dataset.id;
    event.dataTransfer.effectAllowed = "move";
    article.classList.add("dragging");
  });

  board.addEventListener("dragend", () => {
    dragId = null;
    board.querySelectorAll(".column.hover").forEach((c) => c.classList.remove("hover"));
    board.querySelectorAll(".lead-card.dragging").forEach((c) => c.classList.remove("dragging"));
  });

  board.addEventListener("dragover", (event) => {
    const column = event.target.closest(".column");
    if (!column) return;
    event.preventDefault();
    board.querySelectorAll(".column.hover").forEach((c) => {
      if (c !== column) c.classList.remove("hover");
    });
    column.classList.add("hover");
  });

  board.addEventListener("dragleave", (event) => {
    const column = event.target.closest(".column");
    if (column && !column.contains(event.relatedTarget)) column.classList.remove("hover");
  });

  board.addEventListener("drop", (event) => {
    const column = event.target.closest(".column");
    if (!column || !dragId) return;
    event.preventDefault();
    const to = column.dataset.column;
    const id = dragId;
    dragId = null;
    move(id, to);
  });

  board.addEventListener("change", (event) => {
    const select = event.target.closest("select[data-move]");
    if (!select || !select.value) return;
    move(select.dataset.move, select.value);
  });

  load();
};

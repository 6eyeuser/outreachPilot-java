export function esc(value) {
  return String(value ?? "").replace(/[&<>"']/g, (ch) => ({
    "&": "&amp;",
    "<": "&lt;",
    ">": "&gt;",
    '"': "&quot;",
    "'": "&#39;",
  }[ch]));
}

export function shortDate(value) {
  if (!value) return "—";
  const d = new Date(value);
  if (Number.isNaN(d.getTime())) return "—";
  return d.toLocaleDateString("en-IN", { day: "numeric", month: "short", year: "numeric" });
}

export function relativeTime(value) {
  if (!value) return "—";
  const d = new Date(value);
  const diff = Date.now() - d.getTime();
  const mins = Math.round(diff / 60000);
  if (mins < 1) return "just now";
  if (mins < 60) return `${mins}m ago`;
  const hours = Math.round(mins / 60);
  if (hours < 24) return `${hours}h ago`;
  const days = Math.round(hours / 24);
  if (days < 30) return `${days}d ago`;
  return shortDate(d);
}

export function pct(part, whole) {
  if (!whole) return "—";
  return `${Math.round((part / whole) * 100)}%`;
}

export function cap(value) {
  return value ? value.charAt(0).toUpperCase() + value.slice(1) : "";
}

export function label(value) {
  return String(value ?? "").replace(/_/g, " ");
}

export function stageLabel(value) {
  const map = {
    new: "New",
    contacted: "Contacted",
    replied: "Replied",
    meeting: "Meeting",
    won: "Won",
    lost: "Lost",
    suppressed: "Suppressed",
  };
  return map[value] ?? value;
}

const STAGE_CLASSES = {
  new: "chip chip-slate",
  contacted: "chip chip-sky",
  replied: "chip chip-amber",
  meeting: "chip chip-indigo",
  won: "chip chip-emerald",
  lost: "chip chip-rose",
  suppressed: "chip chip-zinc",
};

export function stageBadge(stage) {
  return `<span class="${STAGE_CLASSES[stage] ?? "chip chip-slate"}">${esc(stageLabel(stage))}</span>`;
}

const EMAIL_CLASSES = {
  draft: "chip chip-slate",
  approved: "chip chip-indigo",
  sent: "chip chip-emerald",
  rejected: "chip chip-zinc-light",
  failed: "chip chip-rose",
};

export function emailStatusBadge(status) {
  return `<span class="${EMAIL_CLASSES[status] ?? "chip chip-slate"}">${esc(cap(status))}</span>`;
}

export function scoreBadge(score, reasons) {
  if (score === null || score === undefined) {
    return '<span class="tiny faint">Not scored</span>';
  }
  const tone =
    score >= 70 ? "chip chip-emerald" : score >= 50 ? "chip chip-amber" : "chip chip-slate";
  const list = Array.isArray(reasons) ? reasons : [];
  const title = list.length
    ? list.map((r) => `+${r.points} ${r.reason}`).join("\n")
    : "No reasons recorded yet";
  const suffix = list.length ? '<span class="tiny" style="opacity:.6">/100</span>' : "";
  return `<span class="mono ${tone}" title="${esc(title)}">${esc(score)}${suffix}</span>`;
}

export function factCount(n) {
  const tone = n > 0 ? "chip chip-slate" : "chip chip-zinc faint";
  return `<span class="${tone}">${esc(n)} fact${n === 1 ? "" : "s"}</span>`;
}

export function setChildren(id, html, scope) {
  const node = scope ? scope.querySelector(`#${id}`) : document.getElementById(id);
  if (node) node.innerHTML = html;
}

export function notice(message, kind = "error") {
  return `<p class="notice notice-${kind}">${esc(message)}</p>`;
}

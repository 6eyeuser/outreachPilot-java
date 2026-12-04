import { mountShell } from "./shell.js?v=20261204e";
import { staggerNavLinks } from "./animations.js?v=20261204e";

const LINKS = [
  { href: "/discover.html", label: "Discover" },
  { href: "/leads.html", label: "Leads" },
  { href: "/review.html", label: "Review" },
  { href: "/pipeline.html", label: "Pipeline" },
  { href: "/analytics.html", label: "Analytics" },
];

const LOGO_MARK = `<svg viewBox="0 0 256 256" aria-hidden="true" focusable="false">
  <path fill="currentColor" d="M 0 128 C 70.692 128 128 185.308 128 256 L 64 256 C 64 220.654 35.346 192 0 192 Z M 256 192 C 220.654 192 192 220.654 192 256 L 128 256 C 128 185.308 185.308 128 256 128 Z M 128 0 C 128 70.692 70.692 128 0 128 L 0 64 C 35.346 64 64 35.346 64 0 Z M 192 0 C 192 35.346 220.654 64 256 64 L 256 128 C 185.308 128 128 70.692 128 0 Z" />
</svg>`;

const LOGOUT_ICON = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"
  stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
  <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" />
  <path d="m16 17 5-5-5-5" />
  <path d="M21 12H9" />
</svg>`;

const SIGN_OUT = `<button class="nav-signout" id="nav-signout" type="button"
  aria-label="Sign out" title="Sign out">${LOGOUT_ICON}<span class="nav-signout-label">Sign out</span></button>`;

const SIGN_OUT_DRAWER = `<button class="nav-drawer-signout" id="nav-signout-drawer" type="button">
  ${LOGOUT_ICON}<span>Sign out</span></button>`;

function signOut() {
  if (window.OutreachAuth && typeof window.OutreachAuth.logout === "function") {
    window.OutreachAuth.logout();
  } else {
    window.location.replace("/login.html");
  }
}

function isActive(href, path) {
  if (path === "/" || path === "/index.html" || path === "") return false;
  if (href.startsWith("/leads") && !path.startsWith("/leads")) return false;
  return path.startsWith(href.replace(".html", ""));
}

/** Keeps the persistent navbar's active state in sync without re-rendering it. */
function syncActive() {
  const path = window.location.pathname;
  document.querySelectorAll(".nav-link").forEach((link) => {
    const active = isActive(link.getAttribute("href") || "", path);
    link.classList.toggle("active", active);
    if (active) link.setAttribute("aria-current", "page");
    else link.removeAttribute("aria-current");
  });
}

export async function renderNav() {
  mountShell();
  const nav = document.getElementById("nav");
  if (!nav) return;

  // A soft navigation must never rebuild the navbar: it owns the entrance
  // animation and its listeners, and rebuilding it would make it flicker.
  if (nav.dataset.mounted === "1") {
    syncActive();
    return;
  }
  nav.dataset.mounted = "1";

  const links = LINKS.map(
    (link) =>
      `<a href="${link.href}" class="nav-link anim-nav-link ${isActive(
        link.href,
        window.location.pathname,
      )
        ? "active"
        : ""}">${link.label}</a>`,
  ).join("");

  nav.className = "nav anim-nav";
  nav.innerHTML = `
    <div class="nav-inner">
      <a href="/index.html" class="brand">
        ${LOGO_MARK}
        <span class="brand-name">OutreachPilot</span>
      </a>
      <nav class="nav-links" aria-label="Main">${links}</nav>
      <div class="nav-right">
        <a class="nav-cta" href="/discover.html">Find leads</a>
        ${SIGN_OUT}
        <button class="nav-burger" id="nav-burger" type="button"
                aria-label="Open menu" aria-expanded="false">&#9776;</button>
      </div>
    </div>
    <div class="nav-drawer" id="nav-drawer">
      ${links}
      <a class="nav-cta" href="/discover.html">Find leads</a>
      ${SIGN_OUT_DRAWER}
    </div>`;

  const burger = document.getElementById("nav-burger");
  const drawer = document.getElementById("nav-drawer");
  staggerNavLinks();
  syncActive();
  if (burger && drawer) {
    burger.addEventListener("click", () => {
      const open = drawer.classList.toggle("open");
      burger.setAttribute("aria-expanded", String(open));
    });
  }

  ["nav-signout", "nav-signout-drawer"].forEach((id) => {
    const button = document.getElementById(id);
    if (button) button.addEventListener("click", signOut);
  });
}

export function renderFooter() {
  const footer = document.getElementById("footer");
  if (!footer) return;
  footer.className = "footer";
  footer.innerHTML =
    "Independent portfolio prototype. Sample data only until you configure real providers. " +
    "Every send needs your approval.";
}

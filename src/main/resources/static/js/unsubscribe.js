import { api } from "./api.js?v=20261204e";
import { renderFooter } from "./nav.js?v=20261204e";
import { mountShell } from "./shell.js?v=20261204e";
import { esc, notice } from "./util.js?v=20261204e";

mountShell();
renderFooter();

const params = new URLSearchParams(window.location.search);
const email = params.get("e") ?? "";
const signature = params.get("s") ?? "";
const box = document.getElementById("unsubscribe");

function render(state, error) {
  if (!email || !signature) {
    box.innerHTML = `<p class="small muted mt-3">
      This link is incomplete. Use the opt-out link at the bottom of the email you received.
    </p>`;
    return;
  }
  if (state === "done") {
    box.innerHTML = `<p class="notice notice-ok">
      You're unsubscribed. You won't hear from us again.
    </p>`;
    return;
  }
  box.innerHTML = `
    <p class="small muted mt-3">
      Stop all emails to <span class="bold">${esc(email)}</span>?
    </p>
    <button class="btn btn-primary mt-4" id="confirm" ${
      state === "working" ? "disabled" : ""
    }>${state === "working" ? "Confirming…" : "Confirm opt-out"}</button>
    ${error ? `<p class="notice notice-error">${esc(error)}</p>` : ""}`;

  const button = document.getElementById("confirm");
  button.addEventListener("click", confirm);
}

async function confirm() {
  render("working");
  try {
    await api("/api/unsubscribe", { method: "POST", body: { e: email, s: signature } });
    render("done");
  } catch (e) {
    render("idle", e.message);
  }
}

render("idle");

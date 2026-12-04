/**
 * Demo-only authentication gate.
 *
 * There is exactly one allowed account. The check is intentionally client side:
 * this is a portfolio demo, not a security boundary. The Spring API routes are
 * left untouched.
 *
 * Loaded as a blocking <head> script on protected pages so a signed-out visitor
 * is redirected before the page paints.
 */
(function () {
  "use strict";

  var AUTH_KEY = "outreachpilot_demo_auth";
  var USER_KEY = "outreachpilot_demo_user";
  var DEMO_EMAIL = "demo@outreachpilot.ai";
  var DEMO_PASSWORD = "Outreach@2026";
  var DEFAULT_NEXT = "/index.html";
  var PUBLIC_PAGES = ["/login.html", "/unsubscribe.html"];

  var store = {
    get: function (key) {
      try {
        return window.sessionStorage.getItem(key);
      } catch (err) {
        return null;
      }
    },
    set: function (key, value) {
      try {
        window.sessionStorage.setItem(key, value);
      } catch (err) {
        /* Private mode or storage disabled: the demo gate simply stays closed. */
      }
    },
    remove: function (key) {
      try {
        window.sessionStorage.removeItem(key);
      } catch (err) {
        /* Nothing to clean up. */
      }
    },
  };

  function currentPath() {
    return window.location.pathname + window.location.search + window.location.hash;
  }

  function isPublicPage() {
    return PUBLIC_PAGES.indexOf(window.location.pathname) !== -1;
  }

  /** Only same-origin paths are accepted, so ?next= cannot become an open redirect. */
  function safeNext() {
    var raw = null;
    try {
      raw = new URLSearchParams(window.location.search).get("next");
    } catch (err) {
      raw = null;
    }
    if (!raw) return DEFAULT_NEXT;
    if (raw.charAt(0) !== "/" || raw.charAt(1) === "/" || raw.charAt(1) === "\\") {
      return DEFAULT_NEXT;
    }
    var target = raw.split("?")[0];
    if (target === "/login.html" || target === "/unsubscribe.html") {
      return DEFAULT_NEXT;
    }
    return raw;
  }

  function isAuthenticated() {
    return store.get(AUTH_KEY) === "authenticated";
  }

  if (!isPublicPage() && !isAuthenticated()) {
    window.location.replace("/login.html?next=" + encodeURIComponent(currentPath()));
  }

  window.OutreachAuth = {
    credentials: { email: DEMO_EMAIL, password: DEMO_PASSWORD },
    isAuthenticated: isAuthenticated,
    nextPath: safeNext,

    login: function (email, password) {
      var normalized = String(email == null ? "" : email)
        .trim()
        .toLowerCase();
      var secret = String(password == null ? "" : password);

      if (normalized !== DEMO_EMAIL || secret !== DEMO_PASSWORD) {
        return {
          ok: false,
          message: "Invalid credentials. Only the demo account is authorized to sign in.",
        };
      }

      store.set(AUTH_KEY, "authenticated");
      store.set(
        USER_KEY,
        JSON.stringify({
          email: DEMO_EMAIL,
          name: "Demo User",
          workspace: "Demo Workspace",
          issuedAt: new Date().toISOString(),
        })
      );

      var target = safeNext();
      window.setTimeout(function () {
        window.location.replace(target);
      }, 420);

      return { ok: true, redirectTo: target };
    },

    logout: function () {
      store.remove(AUTH_KEY);
      store.remove(USER_KEY);
      window.location.replace("/login.html");
    },

    user: function () {
      try {
        return JSON.parse(store.get(USER_KEY) || "null");
      } catch (err) {
        return null;
      }
    },
  };
})();

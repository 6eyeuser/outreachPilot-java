/**
 * Zero-reload soft router for the authenticated workspace.
 *
 * The background video, noise filters and navbar live outside #app-content, so a
 * page switch only replaces the unique main region. The video element is never
 * unmounted, which means the wave keeps playing from its current frame.
 *
 * Page modules register themselves on window.PageModules and are invoked once
 * per activation (never twice), so listeners and API requests do not pile up.
 */
(function () {
  "use strict";

  var VERSION = "20261204e";

  var ROUTES = {
    "/": "index",
    "/index.html": "index",
    "/discover.html": "discover",
    "/leads.html": "leads",
    "/review.html": "review",
    "/pipeline.html": "pipeline",
    "/analytics.html": "analytics",
  };

  var PAGE_SCRIPTS = {
    index: "/js/home.js",
    discover: "/js/discover.js",
    leads: "/js/leads.js",
    review: "/js/review.js",
    pipeline: "/js/pipeline.js",
    analytics: "/js/analytics.js",
    lead: "/js/lead.js",
  };

  if (window.__outreachRouter) return;
  window.__outreachRouter = true;
  window.PageModules = window.PageModules || {};

  var pageCache = new Map();
  var pendingFetches = new Map();
  var scriptPromises = new Map();
  var contentEl = null;
  var activation = null;
  var navigationId = 0;

  var reduceMotion =
    window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  function pageFor(pathname) {
    return ROUTES[pathname] || null;
  }

  function normalizeKey(url) {
    var parsed = new URL(url, window.location.href);
    return parsed.pathname === "/" ? "/index.html" : parsed.pathname;
  }

  /** The HTML shell is identical for every query string on a route. */
  function fetchPage(rawUrl) {
    var url = new URL(rawUrl, window.location.href);
    var key = normalizeKey(url.href);
    if (pageCache.has(key)) return Promise.resolve(pageCache.get(key));
    if (pendingFetches.has(key)) return pendingFetches.get(key);

    var request = fetch(url.pathname, {
      credentials: "same-origin",
      headers: { "X-Soft-Navigation": "1" },
    })
      .then(function (response) {
        if (!response.ok) throw new Error("HTTP " + response.status);
        return response.text();
      })
      .then(function (html) {
        pageCache.set(key, html);
        pendingFetches.delete(key);
        return html;
      })
      .catch(function (error) {
        pendingFetches.delete(key);
        throw error;
      });

    pendingFetches.set(key, request);
    return request;
  }

  function prefetch(rawUrl) {
    try {
      var url = new URL(rawUrl, window.location.href);
      if (url.origin !== window.location.origin) return;
      if (!pageFor(url.pathname)) return;
      if (pageCache.has(normalizeKey(url.href)) || pendingFetches.has(normalizeKey(url.href))) return;
      fetchPage(url.href).catch(function () {
        /* Prefetch is opportunistic; a failed warm-up falls back to the click fetch. */
      });
    } catch (error) {
      /* Malformed href: leave it to the browser. */
    }
  }

  function ensureStyles(doc) {
    var links = doc.querySelectorAll('link[rel="stylesheet"][data-page-css]');
    Array.prototype.forEach.call(links, function (incoming) {
      var href = incoming.getAttribute("href");
      if (!href) return;
      var already = Array.prototype.some.call(
        document.querySelectorAll('link[rel="stylesheet"]'),
        function (link) {
          return link.getAttribute("href") === href;
        },
      );
      if (already) return;
      var link = document.createElement("link");
      link.rel = "stylesheet";
      link.href = href;
      link.setAttribute("data-page-css", "");
      document.head.appendChild(link);
    });
  }

  /** Loads the target page module exactly once, then resolves with its init function. */
  function ensureModule(page) {
    var modules = window.PageModules;
    if (typeof modules[page] === "function") return Promise.resolve(modules[page]);
    if (scriptPromises.has(page)) return scriptPromises.get(page);

    var promise = new Promise(function (resolve, reject) {
      var src = PAGE_SCRIPTS[page];
      if (!src) {
        reject(new Error("No module for page " + page));
        return;
      }

      var existing = document.querySelector('script[data-page-module="' + page + '"]');
      var script = existing || document.createElement("script");
      var settled = false;

      function settle(fn) {
        if (settled) return;
        settled = true;
        script.removeEventListener("load", onLoad);
        script.removeEventListener("error", onError);
        fn();
      }

      function onLoad() {
        if (typeof modules[page] === "function") {
          settle(function () {
            resolve(modules[page]);
          });
        } else {
          settle(function () {
            reject(new Error("Module " + page + " did not register"));
          });
        }
      }

      function onError() {
        settle(function () {
          reject(new Error("Could not load " + src));
        });
      }

      if (existing) {
        // By DOMContentLoaded the static tag has already been evaluated.
        Promise.resolve().then(onLoad);
        return;
      }

      script.type = "module";
      script.src = src + "?v=" + VERSION;
      script.setAttribute("data-page-module", page);
      script.addEventListener("load", onLoad);
      script.addEventListener("error", onError);
      document.head.appendChild(script);
    });

    scriptPromises.set(page, promise);
    return promise;
  }

  function updateNav(page) {
    var links = document.querySelectorAll(".nav-link");
    Array.prototype.forEach.call(links, function (link) {
      var href = link.getAttribute("href") || "";
      var target = pageFor(new URL(href, window.location.origin).pathname);
      var active = page !== "index" && target === page;
      link.classList.toggle("active", active);
      if (active) link.setAttribute("aria-current", "page");
      else link.removeAttribute("aria-current");
    });
  }

  function scrollToTop(target) {
    if (window.lenis && typeof window.lenis.scrollTo === "function") {
      window.lenis.scrollTo(0, { immediate: true });
    }
    window.scrollTo(0, 0);

    if (!target) return;
    var hash = target.split("#")[1];
    if (!hash) return;
    window.requestAnimationFrame(function () {
      var node = document.getElementById(decodeURIComponent(hash));
      if (node) node.scrollIntoView({ block: "start" });
    });
  }

  function activate(page, doc, incoming, target) {
    if (activation) activation.abort();
    activation = new AbortController();

    contentEl.className = incoming.className;
    contentEl.setAttribute("data-page", page);
    contentEl.innerHTML = incoming.innerHTML;
    contentEl.classList.add("is-leaving");

    document.title = doc.title;
    document.body.className = doc.body.className || "";

    ensureStyles(doc);
    updateNav(page);
    scrollToTop(target);

    if (window.lenis && typeof window.lenis.resize === "function") window.lenis.resize();

    // Force the faded frame to paint once so removing the class animates in.
    void contentEl.offsetWidth;
    window.requestAnimationFrame(function () {
      contentEl.classList.remove("is-leaving");
    });

    return ensureModule(page)
      .then(function (init) {
        init(contentEl, {
          signal: activation.signal,
          page: page,
          url: target,
          navigate: navigate,
        });
        if (typeof window.initAnimations === "function") {
          window.initAnimations(contentEl, { staggerNav: false });
        }
      })
      .catch(function (error) {
        // A module that cannot boot is a genuine dead end: let the browser load
        // the page normally rather than leaving inert markup on screen.
        console.error("[router]", error);
        window.location.href = target;
      });
  }

  function waitForFade() {
    if (reduceMotion) return Promise.resolve();
    return new Promise(function (resolve) {
      window.setTimeout(resolve, 120);
    });
  }

  function navigate(rawUrl, options) {
    options = options || {};
    var url;
    try {
      url = new URL(rawUrl, window.location.href);
    } catch (error) {
      window.location.href = rawUrl;
      return;
    }

    var page = pageFor(url.pathname);
    if (!page) {
      window.location.href = url.href;
      return;
    }

    var target = url.pathname + url.search + url.hash;
    var id = ++navigationId;

    if (contentEl) contentEl.classList.add("is-leaving");

    Promise.all([fetchPage(url.href), waitForFade()])
      .then(function (results) {
        if (id !== navigationId) return;
        var doc = new DOMParser().parseFromString(results[0], "text/html");
        var incoming = doc.getElementById("app-content");
        if (!incoming) throw new Error("Response has no #app-content");

        if (options.push !== false) {
          window.history.pushState({ soft: true }, "", target);
        }
        return activate(page, doc, incoming, target);
      })
      .catch(function (error) {
        if (id !== navigationId) return;
        console.error("[router]", error);
        if (contentEl) contentEl.classList.remove("is-leaving");
        if (options.push === false) window.location.reload();
        else window.location.href = target;
      });
  }

  function onDocumentClick(event) {
    if (event.defaultPrevented || event.button !== 0) return;
    if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;

    var anchor = event.target.closest ? event.target.closest("a[href]") : null;
    if (!anchor) return;
    if (anchor.target && anchor.target !== "_self") return;
    if (anchor.hasAttribute("download")) return;

    var href = (anchor.getAttribute("href") || "").trim();
    if (!href) return;

    var url;
    try {
      url = new URL(anchor.href, window.location.href);
    } catch (error) {
      return;
    }
    if (url.origin !== window.location.origin) return;
    if (!pageFor(url.pathname)) return;

    var samePage =
      url.pathname === window.location.pathname && url.search === window.location.search;

    event.preventDefault();

    if (samePage && !url.hash) {
      scrollToTop();
      return;
    }
    if (samePage && url.hash) {
      var node = document.getElementById(decodeURIComponent(url.hash.slice(1)));
      if (node) node.scrollIntoView({ block: "start" });
      return;
    }
    navigate(url.pathname + url.search + url.hash, { push: true });
  }

  function onPrefetch(event) {
    var anchor = event.target.closest ? event.target.closest("a[href]") : null;
    if (!anchor) return;
    if (anchor.target && anchor.target !== "_self") return;
    prefetch(anchor.href);
  }

  function boot() {
    contentEl = document.getElementById("app-content");
    if (!contentEl) return;

    if (window.history && "scrollRestoration" in window.history) {
      window.history.scrollRestoration = "manual";
    }
    window.history.replaceState({ soft: true }, "", window.location.href);

    var page = contentEl.getAttribute("data-page") || pageFor(window.location.pathname) || "index";
    if (activation) activation.abort();
    activation = new AbortController();

    ensureModule(page)
      .then(function (init) {
        init(contentEl, {
          signal: activation.signal,
          page: page,
          url: window.location.pathname + window.location.search,
          navigate: navigate,
        });
        if (typeof window.initAnimations === "function") {
          window.initAnimations(contentEl, { staggerNav: false });
        }
        updateNav(page);
      })
      .catch(function (error) {
        console.error("[router]", error);
        window.location.reload();
      });
  }

  document.addEventListener("click", onDocumentClick);
  document.addEventListener("pointerover", onPrefetch, { passive: true });
  document.addEventListener("focusin", onPrefetch);

  window.addEventListener("popstate", function () {
    var page = pageFor(window.location.pathname);
    if (!page) {
      window.location.reload();
      return;
    }
    navigate(window.location.pathname + window.location.search + window.location.hash, {
      push: false,
    });
  });

  window.OutreachRouter = {
    navigate: navigate,
    prefetch: prefetch,
    refresh: function () {
      pageCache.clear();
      navigate(window.location.pathname + window.location.search, { push: false });
    },
  };

  if (document.readyState === "complete") boot();
  else document.addEventListener("DOMContentLoaded", boot, { once: true });
})();

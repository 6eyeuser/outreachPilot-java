(function () {
  "use strict";

  var form = document.getElementById("login-form");
  if (!form) return;

  var auth = window.OutreachAuth || null;
  var card = document.getElementById("login-card");
  var email = document.getElementById("login-email");
  var password = document.getElementById("login-password");
  var errorBox = document.getElementById("login-error");
  var submit = document.getElementById("login-submit");
  var submitLabel = document.getElementById("login-submit-label");
  var demoFill = document.getElementById("demo-fill");
  var toggle = document.getElementById("password-toggle");
  var eyeShow = document.getElementById("eye-show");
  var eyeHide = document.getElementById("eye-hide");
  var session = document.getElementById("login-session");
  var continueLink = document.getElementById("login-continue");

  /* ------------------------------------------------------------- ticker */
  var viewport = document.querySelector(".ticker-viewport");
  var track = document.getElementById("ticker-track");

  if (viewport && track && !window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
    var items = Array.prototype.slice.call(track.children);
    if (items.length > 1) {
      var clone = items[0].cloneNode(true);
      clone.setAttribute("aria-hidden", "true");
      track.appendChild(clone);

      var index = 0;
      var timer = 0;
      var step = function () {
        return viewport.clientHeight;
      };

      var advance = function () {
        index += 1;
        track.style.transform = "translate3d(0, " + -index * step() + "px, 0)";

        if (index >= items.length) {
          // The clone of item 1 is showing; glide back to the real one invisibly.
          window.setTimeout(function () {
            track.style.transition = "none";
            track.style.transform = "translate3d(0, 0, 0)";
            index = 0;
            void track.offsetHeight;
            track.style.transition = "";
          }, 680);
        }
      };

      var start = function () {
        if (!timer) timer = window.setInterval(advance, 2800);
      };
      var stop = function () {
        window.clearInterval(timer);
        timer = 0;
      };

      start();
      document.addEventListener("visibilitychange", function () {
        if (document.hidden) stop();
        else start();
      });
      window.addEventListener("resize", function () {
        track.style.transition = "none";
        track.style.transform = "translate3d(0, " + -index * step() + "px, 0)";
        void track.offsetHeight;
        track.style.transition = "";
      });
    }
  }

  /* ------------------------------------------------------- password eye */
  if (toggle && eyeShow && eyeHide) {
    toggle.addEventListener("click", function () {
      var revealing = password.type === "password";
      password.type = revealing ? "text" : "password";
      toggle.setAttribute("aria-pressed", String(revealing));
      toggle.setAttribute("aria-label", revealing ? "Hide password" : "Show password");
      // SVG elements ignore the HTML `hidden` attribute, so drive display directly.
      eyeShow.style.display = revealing ? "none" : "block";
      eyeHide.style.display = revealing ? "block" : "none";
      password.focus({ preventScroll: true });
    });
  }

  /* ---------------------------------------------------------- validation */
  function clearError() {
    errorBox.hidden = true;
    errorBox.textContent = "";
    email.removeAttribute("aria-invalid");
    password.removeAttribute("aria-invalid");
  }

  function showError(message) {
    errorBox.textContent = message;
    errorBox.hidden = false;
    email.setAttribute("aria-invalid", "true");
    password.setAttribute("aria-invalid", "true");

    card.classList.remove("card-shake");
    void card.offsetWidth;
    card.classList.add("card-shake");
    card.addEventListener(
      "animationend",
      function () {
        card.classList.remove("card-shake");
      },
      { once: true }
    );
  }

  [email, password].forEach(function (field) {
    field.addEventListener("input", clearError);
  });

  /* ------------------------------------------------------ demo credentials */
  if (demoFill) {
    demoFill.addEventListener("click", function () {
      var creds = auth
        ? auth.credentials
        : { email: "demo@outreachpilot.ai", password: "Outreach@2026" };
      email.value = creds.email;
      password.value = creds.password;
      clearError();

      [email, password].forEach(function (field) {
        field.classList.remove("pulse");
        void field.offsetWidth;
        field.classList.add("pulse");
      });
      window.setTimeout(function () {
        email.classList.remove("pulse");
        password.classList.remove("pulse");
      }, 820);

      password.focus({ preventScroll: true });
    });
  }

  /* --------------------------------------------------------------- submit */
  form.addEventListener("submit", function (event) {
    event.preventDefault();
    if (typeof form.reportValidity === "function" && !form.reportValidity()) return;

    if (!auth) {
      showError("Authentication is unavailable. Reload the page and try again.");
      return;
    }

    var result = auth.login(email.value, password.value);
    if (!result.ok) {
      showError(result.message);
      password.select();
      return;
    }

    clearError();
    submit.disabled = true;
    submitLabel.textContent = "Entering workspace…";
  });

  /* --------------------------------------------- already signed in notice */
  if (auth && auth.isAuthenticated()) {
    session.hidden = false;
    continueLink.href = auth.nextPath();
  }
})();

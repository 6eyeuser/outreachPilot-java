/** Shared shell behaviour that survives soft navigation. */
function reducedMotion() {
  return window.matchMedia("(prefers-reduced-motion: reduce)").matches;
}

/** Lenis smooth scrolling. Imported lazily so a missing vendor file never breaks a page. */
async function smoothScroll() {
  if (reducedMotion() || window.lenis) return;
  try {
    const { default: Lenis } = await import("./vendor/lenis.js");
    window.lenis = new Lenis({
      autoRaf: true,
      anchors: true,
      autoToggle: true,
      allowNestedScroll: true,
      naiveDimensions: true,
      stopInertiaOnNavigate: true,
    });
  } catch {
    // Native scrolling stays in place if the vendor file cannot load.
  }
}

function pricingToggle() {
  const toggle = document.getElementById("price-toggle");
  if (!toggle) return;
  const monthly = document.querySelectorAll("[data-monthly]");
  const yearly = document.querySelectorAll("[data-yearly]");
  let yearlyOn = false;
  const apply = () => {
    toggle.classList.toggle("active", yearlyOn);
    toggle.setAttribute("aria-pressed", String(yearlyOn));
    monthly.forEach((n) => (n.hidden = yearlyOn));
    yearly.forEach((n) => (n.hidden = !yearlyOn));
  };
  toggle.addEventListener("click", () => {
    yearlyOn = !yearlyOn;
    apply();
  });
  apply();
}

/**
 * Boots the shared, page-independent behaviours. Reveal observers are started
 * by the router after each content swap, not here, so they always scope the
 * freshly inserted main region.
 */
export function mountShell() {
  smoothScroll();
  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", pricingToggle, { once: true });
  } else {
    pricingToggle();
  }
}

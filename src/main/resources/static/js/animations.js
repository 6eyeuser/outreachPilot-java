/**
 * Aura entrance + scroll animations.
 * Nav links fade down in sequence, and .reveal nodes fade up once they intersect.
 */
function reducedMotion() {
  return window.matchMedia("(prefers-reduced-motion: reduce)").matches;
}

/** Stagger .anim-nav-link delays at 0.04 + i * 0.035 seconds, so the header
 * reads as one quick sweep instead of a slow multi-step cascade. */
export function staggerNavLinks() {
  document.querySelectorAll(".anim-nav-link").forEach((link, index) => {
    if (link.dataset.staggered) return;
    link.dataset.staggered = "1";
    link.style.animationDelay = `${(0.04 + index * 0.035).toFixed(3)}s`;
  });
}

/** Add .is-visible to every .reveal element on first intersection, then unobserve it. */
export function revealOnScroll(root = document) {
  const nodes = [...root.querySelectorAll(".reveal:not([data-revealed])")];
  if (nodes.length === 0) return;
  nodes.forEach((node) => (node.dataset.revealed = "1"));

  if (reducedMotion() || !("IntersectionObserver" in window)) {
    nodes.forEach((node) => node.classList.add("is-visible", "in"));
    return;
  }

  const observer = new IntersectionObserver(
    (entries) => {
      entries.forEach((entry) => {
        if (!entry.isIntersecting) return;
        const delay = entry.target.dataset.delay;
        if (delay) entry.target.style.transitionDelay = `${delay}ms`;
        entry.target.classList.add("is-visible", "in");
        observer.unobserve(entry.target);
      });
    },
    { threshold: 0.12, rootMargin: "0px 0px -32px 0px" },
  );
  nodes.forEach((node) => observer.observe(node));
}

/**
 * @param {ParentNode} root  The freshly inserted #app-content region.
 * @param {{ staggerNav?: boolean }} options  Soft navigation skips the navbar
 *        stagger so the persistent header never re-animates.
 */
export function initAnimations(root = document, options = {}) {
  if (options.staggerNav !== false) staggerNavLinks();
  revealOnScroll(root);
}

// The router is a classic script and calls this hook after every swap.
window.initAnimations = initAnimations;

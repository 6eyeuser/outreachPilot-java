// Background video: dual-buffer crossfade loop so the video never stops or
// hard-cuts. Two stacked <video class="bg-vid"> elements crossfade every 1.2s,
// with a requestAnimationFrame high-precision end-window trigger plus an 'ended'
// safety fallback so the video can never stall or stop.
(function () {
  if (window.__auraBgInit) return;
  window.__auraBgInit = true;

  const vidA = document.getElementById('aura-bg-a');
  const vidB = document.getElementById('aura-bg-b');

  // Fallback if a page only has a single video element
  if (vidA && !vidB) {
    vidA.loop = true;
    vidA.muted = true;
    vidA.play().catch(() => {});
    return;
  }
  if (!vidA || !vidB) return;

  const FADE_SEC = 1.2;
  let active = vidA;
  let standby = vidB;
  let isFading = false;

  const safePlay = (v) => {
    v.muted = true;
    const p = v.play();
    if (p && typeof p.catch === 'function') p.catch(() => {});
  };

  function triggerCrossfade() {
    if (isFading) return;
    isFading = true;

    standby.currentTime = 0;
    safePlay(standby);

    standby.classList.add('is-active');
    active.classList.remove('is-active');

    const prev = active;
    active = standby;
    standby = prev;

    setTimeout(() => {
      standby.pause();
      standby.currentTime = 0;
      isFading = false;
    }, FADE_SEC * 1000 + 80);
  }

  // Hard fallback: if either video ever hits 'ended', immediately loop it
  [vidA, vidB].forEach((v) => {
    v.addEventListener('ended', () => {
      if (v === active && !isFading) {
        triggerCrossfade();
      } else {
        v.currentTime = 0;
      }
    });
  });

  // High-precision loop check via rAF (never misses the end window like timeupdate can)
  function tick() {
    if (!document.hidden && !isFading && active.duration && isFinite(active.duration)) {
      const remaining = active.duration - active.currentTime;
      if (remaining <= FADE_SEC) {
        triggerCrossfade();
      }
    }
    requestAnimationFrame(tick);
  }

  // Start playback immediately
  safePlay(active);
  requestAnimationFrame(tick);

  // Resume cleanly when switching back to this browser tab
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) {
      active.pause();
    } else {
      safePlay(active);
    }
  });
})();

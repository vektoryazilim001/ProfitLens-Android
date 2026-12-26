const STORAGE_KEY = "profitlens-tema";
const normalizeTheme = value => value === "acik" ? "acik" : "koyu";

export function setProfitLensTheme(value) {
  const theme=normalizeTheme(value);
  document.documentElement.dataset.tema=theme;
  try{localStorage.setItem(STORAGE_KEY,theme);}catch{}
  document.querySelectorAll("[data-theme-toggle]").forEach(toggle=>{
    const isDark=theme==="koyu",icon=toggle.querySelector(".theme-toggle-icon");
    if(icon)icon.textContent=isDark?"☼":"☾";
    toggle.setAttribute("aria-label",isDark?"Açık temaya geç":"Koyu temaya geç");
    toggle.setAttribute("aria-pressed",String(!isDark));
  });
  window.dispatchEvent(new CustomEvent("profitlens:theme-change",{detail:theme}));
  return theme;
}

export function initializeProfitLensTheme() {
  let stored = "koyu";
  try {
    stored = normalizeTheme(localStorage.getItem(STORAGE_KEY));
  } catch {
    stored = "koyu";
  }
  setProfitLensTheme(stored);

  document.addEventListener("click", event => {
    const toggle = event.target.closest?.("[data-theme-toggle]");
    if (!toggle) return;
    const current = normalizeTheme(document.documentElement.dataset.tema);
    setProfitLensTheme(current === "koyu" ? "acik" : "koyu");
  });
  window.addEventListener("storage",event=>{if(event.key===STORAGE_KEY)setProfitLensTheme(event.newValue);});

  const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)");
  const observedPlayers = new WeakSet();
  const syncMotion = () => {
    const pause = document.hidden || reducedMotion.matches;
    document.querySelectorAll("lottie-player").forEach(player => {
      if (!observedPlayers.has(player)) {
        observedPlayers.add(player);
        player.addEventListener("ready", syncMotion);
        player.addEventListener("load", syncMotion);
      }
      if (pause) player.pause?.();
      else player.play?.();
    });
  };
  document.addEventListener("visibilitychange", syncMotion);
  reducedMotion.addEventListener?.("change", syncMotion);
  syncMotion();

  window.profitLensTheme = {
    set: setProfitLensTheme,
    syncMotion,
    toggle: () => setProfitLensTheme(
      normalizeTheme(document.documentElement.dataset.tema) === "koyu" ? "acik" : "koyu"
    )
  };
}

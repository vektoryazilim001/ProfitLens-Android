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

  const player = document.getElementById("ambient-lottie");
  const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)");
  const syncAnimation = () => {
    if (!player) return;
    if (document.hidden || reducedMotion.matches) {
      player.pause?.();
    } else {
      player.play?.();
    }
  };
  document.addEventListener("visibilitychange", syncAnimation);
  reducedMotion.addEventListener?.("change", syncAnimation);
  player?.addEventListener("ready", syncAnimation);
  player?.addEventListener("load", syncAnimation);
  syncAnimation();

  window.profitLensTheme = {
    set: setProfitLensTheme,
    toggle: () => setProfitLensTheme(
      normalizeTheme(document.documentElement.dataset.tema) === "koyu" ? "acik" : "koyu"
    )
  };
}

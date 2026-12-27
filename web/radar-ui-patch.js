// Radar v2 dual-tab and transfer handlers (safe DOM)
function bindRadarTabs() {
  const searchTab = document.getElementById("radar-tab-search");
  const urlTab = document.getElementById("radar-tab-url");
  const searchPanel = document.getElementById("radar-search-panel");
  const urlPanel = document.getElementById("radar-url-panel");
  if (!searchTab || !urlTab) return;
  const activate = (mode) => {
    searchTab.classList.toggle("active", mode === "search");
    urlTab.classList.toggle("active", mode === "url");
    if (searchPanel) searchPanel.classList.toggle("hidden", mode !== "search");
    if (urlPanel) urlPanel.classList.toggle("hidden", mode !== "url");
  };
  searchTab.addEventListener("click", () => activate("search"));
  urlTab.addEventListener("click", () => activate("url"));
}

function transferMedianToCalculator() {
  const medianEl = document.getElementById("radar-median-price");
  const priceInput = document.getElementById("price");
  if (!medianEl || !priceInput) return;
  const raw = medianEl.textContent || "";
  const num = Number(raw.replace(/[^\d,.-]/g, "").replace(",", "."));
  if (!Number.isFinite(num) || num <= 0) {
    toast("Aktarılacak geçerli medyan fiyat bulunamadı.");
    return;
  }
  priceInput.value = num.toFixed(2);
  showPage("calculator");
  calculate();
  toast("Satış fiyatı medyan fiyatla güncellendi.");
}

function renderNumericalLegend(calc) {
  const legend = document.getElementById("numerical-legend");
  if (!legend || !calc) return;
  const price = calc.price || 1;
  const items = [
    ["Maliyet", calc.cost || 0],
    ["Komisyon+Vergi", (calc.commission || 0) + (calc.taxShare || 0)],
    ["Kargo", calc.shipping || 0],
    ["Diğer", (calc.extra || 0) + (calc.returnReserve || 0)],
  ];
  legend.replaceChildren();
  items.forEach(([label, amount]) => {
    const span = document.createElement("span");
    const pct = price > 0 ? (amount / price * 100).toFixed(1) : "0.0";
    span.textContent = `${label}: ${money(amount)} (%${pct})`;
    legend.append(span);
  });
}

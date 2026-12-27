// Radar v2 dual-tab, numerical legend and transfer (safe DOM, auto-inject)
(function initRadarUI() {
  // Inject stylesheet if not present
  if (!document.querySelector('link[href*="legend-additions.css"]')) {
    const link = document.createElement("link");
    link.rel = "stylesheet";
    link.href = "./legend-additions.css";
    document.head.appendChild(link);
  }

  function injectNumericalLegend() {
    const breakdown = document.querySelector(".cost-breakdown");
    if (!breakdown || document.getElementById("numerical-legend")) return;
    const legend = document.createElement("div");
    legend.id = "numerical-legend";
    legend.className = "numerical-legend";
    breakdown.appendChild(legend);
  }

  function injectRadarTabs() {
    const radarForm = document.getElementById("radar-form");
    if (!radarForm || document.getElementById("radar-tab-search")) return;
    const tabs = document.createElement("div");
    tabs.className = "radar-tabs";
    tabs.innerHTML = ""; // avoid innerHTML for XSS; build with DOM
    const searchBtn = document.createElement("button");
    searchBtn.type = "button";
    searchBtn.id = "radar-tab-search";
    searchBtn.className = "active";
    searchBtn.textContent = "Piyasa Taraması";
    const urlBtn = document.createElement("button");
    urlBtn.type = "button";
    urlBtn.id = "radar-tab-url";
    urlBtn.textContent = "Ürün Linki Analizi";
    tabs.append(searchBtn, urlBtn);
    radarForm.parentNode.insertBefore(tabs, radarForm);

    // Match mode selector
    const modeSelect = document.createElement("select");
    modeSelect.id = "radar-match-mode";
    modeSelect.innerHTML = "";
    ["broad", "strict"].forEach(m => {
      const opt = document.createElement("option");
      opt.value = m;
      opt.textContent = m === "broad" ? "Yakın Pazar Sonuçları" : "Tam Eşleşme";
      modeSelect.appendChild(opt);
    });
    const modeField = document.createElement("div");
    modeField.className = "field";
    const modeLabel = document.createElement("label");
    modeLabel.textContent = "Eşleşme modu";
    modeLabel.htmlFor = "radar-match-mode";
    modeField.append(modeLabel, modeSelect);
    radarForm.querySelector(".form-grid")?.prepend(modeField);

    // URL panel
    const urlPanel = document.createElement("div");
    urlPanel.id = "radar-url-panel";
    urlPanel.className = "hidden";
    const urlLabel = document.createElement("label");
    urlLabel.textContent = "Ürün linki (Trendyol / Hepsiburada / Amazon TR / n11)";
    const urlInput = document.createElement("input");
    urlInput.id = "radar-url-input";
    urlInput.type = "url";
    urlInput.placeholder = "https://www.trendyol.com/...-p-123";
    const urlSubmit = document.createElement("button");
    urlSubmit.type = "button";
    urlSubmit.className = "primary-button";
    urlSubmit.textContent = "Linki analiz et →";
    urlSubmit.addEventListener("click", () => {
      const url = urlInput.value.trim();
      if (!url) return;
      // Trigger existing radar flow with mode=url (expects global handler)
      if (typeof window.runRadarUrl === "function") window.runRadarUrl(url);
      else toast("URL analizi henüz bağlanmadı.");
    });
    urlPanel.append(urlLabel, urlInput, urlSubmit);
    radarForm.parentNode.insertBefore(urlPanel, radarForm.nextSibling);

    // Bind tabs
    const activate = (mode) => {
      searchBtn.classList.toggle("active", mode === "search");
      urlBtn.classList.toggle("active", mode === "url");
      radarForm.classList.toggle("hidden", mode !== "search");
      urlPanel.classList.toggle("hidden", mode !== "url");
    };
    searchBtn.addEventListener("click", () => activate("search"));
    urlBtn.addEventListener("click", () => activate("url"));
  }

  function injectTransferButton() {
    const range = document.getElementById("radar-price-range");
    if (!range || document.getElementById("radar-transfer-btn")) return;
    const btn = document.createElement("button");
    btn.id = "radar-transfer-btn";
    btn.type = "button";
    btn.className = "outline-button";
    btn.textContent = "Bu Fiyatı Hesaplayıcıya Aktar →";
    btn.addEventListener("click", transferMedianToCalculator);
    range.parentNode?.appendChild(btn);
    // Median display target
    if (!document.getElementById("radar-median-price")) {
      const med = document.createElement("strong");
      med.id = "radar-median-price";
      med.style.display = "none";
      range.appendChild(med);
    }
  }

  function transferMedianToCalculator() {
    const medianEl = document.getElementById("radar-median-price");
    const priceInput = document.getElementById("price");
    if (!medianEl || !priceInput) {
      toast("Medyan fiyat veya satış alanı bulunamadı.");
      return;
    }
    const raw = medianEl.textContent || "";
    const num = Number(raw.replace(/[^\d,.-]/g, "").replace(",", "."));
    if (!Number.isFinite(num) || num <= 0) {
      toast("Aktarılacak geçerli medyan fiyat yok.");
      return;
    }
    priceInput.value = num.toFixed(2);
    if (typeof showPage === "function") showPage("calculator");
    if (typeof calculate === "function") calculate();
    toast("Satış fiyatı medyan fiyatla güncellendi.");
  }

  function renderNumericalLegend(calc) {
    const legend = document.getElementById("numerical-legend");
    if (!legend || !calc) return;
    const price = Number(calc.price) || 1;
    const items = [
      ["Maliyet", Number(calc.cost) || 0],
      ["Komisyon+Vergi", (Number(calc.commission) || 0) + (Number(calc.taxShare) || 0)],
      ["Kargo", Number(calc.shipping) || 0],
      ["Diğer", (Number(calc.extra) || 0) + (Number(calc.returnReserve) || 0)],
    ];
    legend.replaceChildren();
    items.forEach(([label, amount]) => {
      const span = document.createElement("span");
      const pct = price > 0 ? (amount / price * 100).toFixed(1) : "0.0";
      span.textContent = `${label}: ${money(amount)} (%${pct})`;
      legend.append(span);
    });
  }

  // Hook into calculate if available
  const originalCalculate = window.calculate;
  if (typeof originalCalculate === "function") {
    window.calculate = function (...args) {
      const result = originalCalculate.apply(this, args);
      // best-effort: try to read current form values
      try {
        const calc = typeof calculateProfit === "function"
          ? calculateProfit({
              price: Number(document.getElementById("price")?.value) || 0,
              cost: Number(document.getElementById("cost")?.value) || 0,
              fee: Number(document.getElementById("fee")?.value) || 0,
              shipping: Number(document.getElementById("shipping")?.value) || 0,
              extra: Number(document.getElementById("extra")?.value) || 0,
            })
          : null;
        if (calc) renderNumericalLegend(calc);
      } catch (_) {}
      return result;
    };
  }

  // Run injections when workspace is ready
  function tryInject() {
    injectNumericalLegend();
    injectRadarTabs();
    injectTransferButton();
  }
  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", tryInject);
  } else {
    tryInject();
  }
  // Also observe for late-mounted workspace
  const observer = new MutationObserver(() => tryInject());
  observer.observe(document.body || document.documentElement, { childList: true, subtree: true });
  setTimeout(() => observer.disconnect(), 8000);
})();

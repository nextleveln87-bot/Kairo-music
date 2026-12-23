const versionUrl = new URL("version.json", document.baseURI);
const fallbackArm64 = "https://github.com/nextleveln87-bot/Kairo-music/releases/latest/download/Kairo-Music-v1.0.5-arm64.apk";
const fallbackUniversal = "https://github.com/nextleveln87-bot/Kairo-music/releases/latest/download/Kairo-Music-v1.0.5-universal.apk";

/**
 * Adsterra web monetization configuration (zero-cost github.io display/native banners only).
 * Keep popunders, redirects, social bars, and smartlinks disabled in your Adsterra dashboard.
 * Leave keys/URLs empty or set `enabled: false` to keep all ad containers completely hidden.
 */
const AD_CONFIG = {
  // Flip to true after pasting at least one Adsterra zone key / script URL below.
  enabled: true,

  // "regional": requires explicit opt-in before loading ads in EEA/UK/CH and respects GPC;
  //             outside those regions loads configured slots with an instant Disable notice.
  // "opt-in":   requires explicit click ("Allow web ads") everywhere before loading any ad script.
  consentMode: "regional",

  // Slot 1 on Desktop (>= 768px): Adsterra 728x90 Leaderboard banner
  leaderboard728x90: {
    key: "8238fa2cfda7fa2389666ded03f12e43",
    scriptUrl: "https://bauval.org/22/8238fa2cfda7fa2389666ded03f12e43",
  },

  // Slot 1 on Mobile (< 768px, and Desktop fallback if 728x90 is blank): Adsterra 300x250 banner
  rectangle300x250Primary: {
    key: "02014976d37d8b47619c9f0e6c842bc2",
    scriptUrl: "https://bauval.org/22/02014976d37d8b47619c9f0e6c842bc2",
  },

  // Slot 2 (Optional): Adsterra Native Banner (disabled/hidden while empty)
  nativeBanner: {
    containerId: "", // Paste the div ID without "#", e.g. "container-0123456789abcdef"
    scriptUrl: "", // Paste the full Native Banner invoke.js URL from Adsterra
  },

  // Slot 3 (Optional, lower page): Secondary Adsterra 300x250 Medium Rectangle (disabled/hidden while empty)
  rectangle300x250Secondary: {
    key: "", // Paste a second 32-char Adsterra 300x250 key
    scriptUrl: "", // Optional full invoke.js URL
  },
};

const CONSENT_STORAGE_KEY = "kairo_web_ad_consent";
const MAX_SLOTS_PER_PAGE = 3;

let adLoadQueue = Promise.resolve();
let adGeneration = 0;
let adObserver = null;

async function loadReleaseInfo() {
  const hasReleaseTargets = document.querySelector("[data-arm64], [data-universal], [data-version], [data-changelog]");
  if (!hasReleaseTargets) return;

  try {
    const response = await fetch(versionUrl, { cache: "no-store" });
    if (!response.ok) throw new Error(`Release metadata returned ${response.status}`);
    const info = await response.json();
    const arm64 = document.querySelector("[data-arm64]");
    const universal = document.querySelector("[data-universal]");
    if (arm64) arm64.href = info.arm64ApkUrl || fallbackArm64;
    if (universal) universal.href = info.universalApkUrl || fallbackUniversal;
    document.querySelectorAll("[data-version]").forEach((node) => {
      node.textContent = info.versionName || info.latestVersionName || "Latest";
    });
    const changelog = document.querySelector("[data-changelog]");
    if (changelog && Array.isArray(info.changelog)) {
      changelog.replaceChildren(...info.changelog.map((entry) => {
        const li = document.createElement("li");
        li.textContent = entry;
        return li;
      }));
    }
  } catch (error) {
    console.warn("Could not load Kairo Music release information.", error);
  }
}

function sanitizeHttpsUrl(rawUrl) {
  if (typeof rawUrl !== "string") return "";
  const trimmed = rawUrl.trim();
  if (!trimmed) return "";
  const normalized = trimmed.startsWith("//") ? `https:${trimmed}` : trimmed;
  try {
    const parsed = new URL(normalized);
    return parsed.protocol === "https:" ? parsed.toString() : "";
  } catch {
    return "";
  }
}

function extractKeyFromInvokeUrl(scriptUrl) {
  const match = scriptUrl.match(/\/([A-Za-z0-9]{16,64})\/invoke\.js(?:[?#]|$)/);
  return match ? match[1] : "";
}

function resolveDisplayUnit(unitConfig, width, height) {
  if (!unitConfig) return null;
  let key = typeof unitConfig.key === "string" ? unitConfig.key.trim() : "";
  let scriptUrl = sanitizeHttpsUrl(unitConfig.scriptUrl);
  if (!key && scriptUrl) {
    key = extractKeyFromInvokeUrl(scriptUrl);
  }
  if (!/^[A-Za-z0-9_-]{8,128}$/.test(key)) return null;
  if (!scriptUrl) {
    scriptUrl = `https://www.highperformanceformat.com/${encodeURIComponent(key)}/invoke.js`;
  }
  return { type: "banner", key, width, height, scriptUrl };
}

function resolveNativeUnit(unitConfig) {
  if (!unitConfig) return null;
  const containerId = typeof unitConfig.containerId === "string"
    ? unitConfig.containerId.trim().replace(/^#/, "")
    : "";
  const scriptUrl = sanitizeHttpsUrl(unitConfig.scriptUrl);
  if (!/^[A-Za-z0-9_-]{4,128}$/.test(containerId) || !scriptUrl) return null;
  return { type: "native", containerId, scriptUrl };
}

function resolveSlotUnit(slotName) {
  const isDesktop = window.matchMedia && window.matchMedia("(min-width: 768px)").matches;
  switch (slotName) {
    case "responsive-banner":
      if (isDesktop) {
        return (
          resolveDisplayUnit(AD_CONFIG.leaderboard728x90, 728, 90) ||
          resolveDisplayUnit(AD_CONFIG.rectangle300x250Primary, 300, 250)
        );
      }
      return resolveDisplayUnit(AD_CONFIG.rectangle300x250Primary, 300, 250);
    case "native-banner":
      return resolveNativeUnit(AD_CONFIG.nativeBanner);
    case "secondary-rectangle":
      return resolveDisplayUnit(AD_CONFIG.rectangle300x250Secondary, 300, 250);
    default:
      return null;
  }
}

function hasAnyConfiguredAd() {
  return Boolean(
    resolveDisplayUnit(AD_CONFIG.leaderboard728x90, 728, 90) ||
    resolveDisplayUnit(AD_CONFIG.rectangle300x250Primary, 300, 250) ||
    resolveNativeUnit(AD_CONFIG.nativeBanner) ||
    resolveDisplayUnit(AD_CONFIG.rectangle300x250Secondary, 300, 250)
  );
}

function readConsent() {
  try {
    const val = window.localStorage.getItem(CONSENT_STORAGE_KEY);
    return val === "granted" || val === "declined" ? val : "";
  } catch {
    return "";
  }
}

function writeConsent(value) {
  try {
    window.localStorage.setItem(CONSENT_STORAGE_KEY, value);
  } catch {
    // Ignore storage errors in strict/private browsing contexts.
  }
}

function isOptInRequiredRegion() {
  if (AD_CONFIG.consentMode === "opt-in") return true;
  if (navigator.globalPrivacyControl === true) return true;
  try {
    const tz = Intl.DateTimeFormat().resolvedOptions().timeZone || "";
    if (!tz || tz === "UTC" || tz === "Etc/UTC") return true;
    return (
      tz.startsWith("Europe/") ||
      tz === "Atlantic/Reykjavik" ||
      tz === "Atlantic/Canary" ||
      tz === "Atlantic/Faroe" ||
      tz === "Atlantic/Madeira" ||
      tz === "Atlantic/Azores" ||
      tz === "Arctic/Longyearbyen"
    );
  } catch {
    return true;
  }
}

function teardownAds() {
  adGeneration += 1;
  if (adObserver) {
    adObserver.disconnect();
    adObserver = null;
  }
  document.querySelectorAll("[data-ad-slot]").forEach((slotEl) => {
    slotEl.hidden = true;
    delete slotEl.dataset.adLoaded;
    const frameEl = slotEl.querySelector("[data-ad-frame]");
    if (frameEl) {
      frameEl.className = "ad-frame";
      frameEl.replaceChildren();
    }
  });
}

function mountSlot(slotEl, unit, generation) {
  if (generation !== adGeneration || slotEl.dataset.adLoaded === "true") return;
  const frameEl = slotEl.querySelector("[data-ad-frame]");
  if (!frameEl) return;
  slotEl.dataset.adLoaded = "true";

  if (unit.type === "native") {
    const target = document.createElement("div");
    target.id = unit.containerId;
    const script = document.createElement("script");
    script.async = true;
    script.setAttribute("data-cfasync", "false");
    script.src = unit.scriptUrl;
    script.onerror = () => {
      slotEl.hidden = true;
    };
    frameEl.replaceChildren(target, script);
    return;
  }

  adLoadQueue = adLoadQueue.then(() => new Promise((resolve) => {
    if (generation !== adGeneration || readConsent() === "declined") {
      resolve();
      return;
    }

    window.atOptions = {
      key: unit.key,
      format: "iframe",
      height: unit.height,
      width: unit.width,
      params: {},
    };

    const script = document.createElement("script");
    script.type = "text/javascript";
    script.async = false;
    script.setAttribute("data-cfasync", "false");
    script.src = unit.scriptUrl;

    let settled = false;
    const done = () => {
      if (settled) return;
      settled = true;
      resolve();
    };
    const timer = window.setTimeout(done, 6000);
    script.onload = () => {
      window.clearTimeout(timer);
      done();
    };
    script.onerror = () => {
      window.clearTimeout(timer);
      slotEl.hidden = true;
      done();
    };

    frameEl.appendChild(script);
  }));
}

function activateAds() {
  teardownAds();
  const generation = adGeneration;
  const slots = Array.from(document.querySelectorAll("[data-ad-slot]"));
  const activePairs = [];

  for (const slotEl of slots) {
    if (activePairs.length >= MAX_SLOTS_PER_PAGE) {
      slotEl.hidden = true;
      continue;
    }
    const unit = resolveSlotUnit(slotEl.getAttribute("data-ad-slot"));
    const frameEl = slotEl.querySelector("[data-ad-frame]");
    if (!unit || !frameEl) {
      slotEl.hidden = true;
      continue;
    }

    frameEl.className = unit.type === "native"
      ? "ad-frame ad-frame--native"
      : `ad-frame ad-frame--${unit.width}x${unit.height}`;
    slotEl.hidden = false;
    activePairs.push({ slotEl, unit });
  }

  if (activePairs.length === 0) return;

  if ("IntersectionObserver" in window) {
    adObserver = new IntersectionObserver((entries, observer) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) continue;
        const pair = activePairs.find((item) => item.slotEl === entry.target);
        observer.unobserve(entry.target);
        if (pair) mountSlot(pair.slotEl, pair.unit, generation);
      }
    }, { rootMargin: "250px 0px" });

    activePairs.forEach((pair) => adObserver.observe(pair.slotEl));
  } else {
    activePairs.forEach((pair) => mountSlot(pair.slotEl, pair.unit, generation));
  }
}

function removeConsentBar() {
  const existing = document.querySelector("[data-consent-bar]");
  if (existing) existing.remove();
}

function showConsentBar(strictOptIn) {
  removeConsentBar();
  const bar = document.createElement("aside");
  bar.className = "consent-bar";
  bar.setAttribute("data-consent-bar", "");
  bar.setAttribute("aria-label", "Web advertising preferences");

  const text = document.createElement("p");
  text.append("This site uses Adsterra web ads (cookies/storage) to support Kairo Music. The Android app is 100% ad-free. ");
  const policyLink = document.createElement("a");
  policyLink.href = "privacy-policy.html";
  policyLink.textContent = "Privacy policy";
  text.appendChild(policyLink);

  const actions = document.createElement("div");
  actions.className = "consent-actions";

  const acceptBtn = document.createElement("button");
  acceptBtn.type = "button";
  acceptBtn.className = "button primary small";
  acceptBtn.textContent = strictOptIn ? "Allow web ads" : "Keep ads";
  acceptBtn.addEventListener("click", () => {
    writeConsent("granted");
    removeConsentBar();
    activateAds();
  });

  const declineBtn = document.createElement("button");
  declineBtn.type = "button";
  declineBtn.className = "button small";
  declineBtn.textContent = strictOptIn ? "No ads" : "Disable ads";
  declineBtn.addEventListener("click", () => {
    writeConsent("declined");
    removeConsentBar();
    teardownAds();
  });

  actions.append(acceptBtn, declineBtn);
  bar.append(text, actions);
  document.body.appendChild(bar);
}

function initWebAds() {
  if (!AD_CONFIG.enabled || !hasAnyConfiguredAd()) {
    teardownAds();
    return;
  }

  document.querySelectorAll("[data-ad-preferences]").forEach((btn) => {
    btn.hidden = false;
    btn.addEventListener("click", () => {
      showConsentBar(isOptInRequiredRegion());
    });
  });

  const storedConsent = readConsent();
  const strictOptIn = isOptInRequiredRegion();

  if (storedConsent === "declined") {
    teardownAds();
    return;
  }

  if (storedConsent === "granted") {
    activateAds();
    return;
  }

  // First visit: block ads until explicit consent in opt-in regions or when GPC is set.
  if (strictOptIn) {
    teardownAds();
    showConsentBar(true);
    return;
  }

  activateAds();
  showConsentBar(false);
}

loadReleaseInfo();
initWebAds();

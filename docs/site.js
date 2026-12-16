const versionUrl = new URL("version.json", document.baseURI);
const fallbackArm64 = "https://github.com/nextleveln87-bot/Kairo-music/releases/latest/download/Kairo-Music-v1.4.12-arm64.apk";
const fallbackUniversal = "https://github.com/nextleveln87-bot/Kairo-music/releases/latest/download/Kairo-Music-v1.4.12-universal.apk";

async function loadReleaseInfo() {
  try {
    const response = await fetch(versionUrl, { cache: "no-store" });
    if (!response.ok) throw new Error(`Release metadata returned ${response.status}`);
    const info = await response.json();
    const arm64 = document.querySelector("[data-arm64]");
    const universal = document.querySelector("[data-universal]");
    if (arm64 && info.arm64ApkUrl) arm64.href = info.arm64ApkUrl;
    if (universal && info.universalApkUrl) universal.href = info.universalApkUrl;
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

loadReleaseInfo();

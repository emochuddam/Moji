(async function showRelease() {
  const root = "https://github.com/emochuddam/Moji/releases/";
  try {
    const fromBuild = await fetch("./release.json", { cache: "no-cache" });
    if (!fromBuild.ok) return;
    const release = await fromBuild.json();
    if (!release.version || !release.apk || !(release.apk.startsWith(root + "download/") ||
        /^\.\/moji-\d+\.\d+\.\d+-preview\.apk$/.test(release.apk))) return;
    const download = document.getElementById("download");
    download.href = release.apk;
    download.textContent = "Download APK";
    document.getElementById("release-status").textContent = "Android 11 and later · " + release.version;
    document.getElementById("release-title").textContent = "Version " + release.version;
    document.getElementById("release-notes").textContent = release.notes || "View the GitHub release for details.";
  } catch {
    // Keep the release-history link visible when metadata is unavailable.
  }
})();

import { ref } from 'vue';

declare const __NOTALLYX_APP_VERSION__: string;

export interface ReleaseAssetInfo {
  name: string;
  url: string;
}

export interface ReleaseAssets {
  tagName: string;
  version: string;
  releaseUrl: string;
  resolvedFromApi: boolean;
  androidApk: ReleaseAssetInfo;
  windowsMsi: ReleaseAssetInfo;
  macosArm64Dmg: ReleaseAssetInfo;
  macosX64Dmg: ReleaseAssetInfo;
  linuxDeb: ReleaseAssetInfo;
  linuxRpm: ReleaseAssetInfo;
}

export const GOOGLE_PLAY_URL =
  'https://play.google.com/store/apps/details?id=com.philkes.notallyx';
export const FDROID_URL = 'https://f-droid.org/en/packages/com.philkes.notallyx';
export const IZZYONDROID_URL =
  'https://apt.izzysoft.de/fdroid/index/apk/com.philkes.notallyx';
export const RELEASES_PAGE_URL =
  'https://github.com/Crustack/NotallyX/releases/latest';
const RELEASES_API_URL =
  'https://api.github.com/repos/Crustack/NotallyX/releases/latest';
const CACHE_KEY = 'notallyx_latest_release_v1';
const CACHE_TTL_MS = 15 * 60 * 1000;

const BUILD_VERSION =
  typeof __NOTALLYX_APP_VERSION__ === 'string' && __NOTALLYX_APP_VERSION__
    ? __NOTALLYX_APP_VERSION__
    : '1.0.0';

function makeDefaultRelease(version: string): ReleaseAssets {
  const tag = version.startsWith('v') ? version : `v${version}`;
  const cleanVer = version.replace(/^v/, '');
  const base = `https://github.com/Crustack/NotallyX/releases/download/${tag}`;
  return {
    tagName: tag,
    version: cleanVer,
    releaseUrl: RELEASES_PAGE_URL,
    resolvedFromApi: false,
    androidApk: {
      name: `NotallyX-${cleanVer}.apk`,
      url: `${base}/NotallyX-${cleanVer}.apk`,
    },
    windowsMsi: {
      name: `NotallyX-${cleanVer}-windows-x64.msi`,
      url: `${base}/NotallyX-${cleanVer}-windows-x64.msi`,
    },
    macosArm64Dmg: {
      name: `NotallyX-${cleanVer}-macos-arm64.dmg`,
      url: `${base}/NotallyX-${cleanVer}-macos-arm64.dmg`,
    },
    macosX64Dmg: {
      name: `NotallyX-${cleanVer}-macos-x64.dmg`,
      url: `${base}/NotallyX-${cleanVer}-macos-x64.dmg`,
    },
    linuxDeb: {
      name: `NotallyX-${cleanVer}-linux-amd64.deb`,
      url: `${base}/NotallyX-${cleanVer}-linux-amd64.deb`,
    },
    linuxRpm: {
      name: `NotallyX-${cleanVer}-linux-x86_64.rpm`,
      url: `${base}/NotallyX-${cleanVer}-linux-x86_64.rpm`,
    },
  };
}

const sharedRelease = ref<ReleaseAssets>(makeDefaultRelease(BUILD_VERSION));
let inflightPromise: Promise<void> | null = null;

function pickAsset(
  assets: Array<{ name?: string; browser_download_url?: string }>,
  preferredSuffix: string,
  fallbackSuffix: string,
  defaultAsset: ReleaseAssetInfo
): ReleaseAssetInfo {
  const normalized = assets
    .filter((a) => a.name && a.browser_download_url)
    .map((a) => ({
      name: a.name as string,
      lower: (a.name as string).toLowerCase(),
      url: a.browser_download_url as string,
    }));

  const exact = normalized.find((a) => a.lower.endsWith(preferredSuffix));
  if (exact) return { name: exact.name, url: exact.url };
  const fallback = normalized.find((a) => a.lower.endsWith(fallbackSuffix));
  if (fallback) return { name: fallback.name, url: fallback.url };
  return defaultAsset;
}

async function fetchLatestReleaseOnce(): Promise<void> {
  if (typeof window === 'undefined') return;

  try {
    const cachedRaw = window.sessionStorage.getItem(CACHE_KEY);
    if (cachedRaw) {
      const cached = JSON.parse(cachedRaw) as {
        fetchedAt: number;
        data: ReleaseAssets;
      };
      if (Date.now() - cached.fetchedAt < CACHE_TTL_MS && cached.data?.tagName) {
        sharedRelease.value = cached.data;
        return;
      }
    }
  } catch {
    // Ignore storage access errors
  }

  try {
    const resp = await fetch(RELEASES_API_URL, {
      headers: { Accept: 'application/vnd.github+json' },
    });
    if (!resp.ok) return;
    const json = (await resp.json()) as {
      tag_name?: string;
      html_url?: string;
      assets?: Array<{ name?: string; browser_download_url?: string }>;
    };
    if (!json.tag_name) return;

    const defaults = makeDefaultRelease(json.tag_name);
    const assets = Array.isArray(json.assets) ? json.assets : [];
    const parsed: ReleaseAssets = {
      tagName: json.tag_name,
      version: json.tag_name.replace(/^v/, ''),
      releaseUrl: json.html_url || RELEASES_PAGE_URL,
      resolvedFromApi: true,
      androidApk: pickAsset(assets, '.apk', '.apk', defaults.androidApk),
      windowsMsi: pickAsset(assets, '-windows-x64.msi', '.msi', defaults.windowsMsi),
      macosArm64Dmg: pickAsset(assets, '-macos-arm64.dmg', '.dmg', defaults.macosArm64Dmg),
      macosX64Dmg: pickAsset(assets, '-macos-x64.dmg', '.dmg', defaults.macosX64Dmg),
      linuxDeb: pickAsset(assets, '-linux-amd64.deb', '.deb', defaults.linuxDeb),
      linuxRpm: pickAsset(assets, '-linux-x86_64.rpm', '.rpm', defaults.linuxRpm),
    };

    sharedRelease.value = parsed;
    try {
      window.sessionStorage.setItem(
        CACHE_KEY,
        JSON.stringify({ fetchedAt: Date.now(), data: parsed })
      );
    } catch {
      // Ignore storage write errors
    }
  } catch {
    // Network/rate-limit failure: keep build-version defaults
  }
}

export function useLatestRelease() {
  function refresh() {
    if (typeof window === 'undefined') return;
    if (!inflightPromise) {
      inflightPromise = fetchLatestReleaseOnce().finally(() => {
        inflightPromise = null;
      });
    }
  }

  return {
    release: sharedRelease,
    refresh,
  };
}

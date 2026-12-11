<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';
import { withBase } from 'vitepress';
import {
  FDROID_URL,
  GOOGLE_PLAY_URL,
  IZZYONDROID_URL,
  useLatestRelease,
} from '../composables/useLatestRelease';

type DetectedPlatform = 'android' | 'windows' | 'macos' | 'linux' | 'other';
type DetectedLinuxDistro = 'deb' | 'rpm' | 'unknown';

interface DownloadOption {
  id: string;
  platform: DetectedPlatform;
  label: string;
  detail: string;
  href: string;
  isDirect: boolean;
  external: boolean;
  recommended?: boolean;
}

const detectedPlatform = ref<DetectedPlatform>('other');
const detectedLinuxDistro = ref<DetectedLinuxDistro>('unknown');
const menuOpen = ref(false);
const rootRef = ref<HTMLElement | null>(null);
const { release, refresh } = useLatestRelease();

function detectClientPlatform(): DetectedPlatform {
  if (typeof navigator === 'undefined') return 'other';
  const ua = (navigator.userAgent || '').toLowerCase();
  const uaDataPlatform = (
    (navigator as Navigator & { userAgentData?: { platform?: string } }).userAgentData?.platform ||
    ''
  ).toLowerCase();
  const platform = (uaDataPlatform || navigator.platform || '').toLowerCase();

  if (ua.includes('android') || platform.includes('android')) {
    return 'android';
  }
  if (/iphone|ipad|ipod/.test(ua)) {
    return 'other';
  }
  if (platform.includes('win') || ua.includes('windows')) {
    return 'windows';
  }
  if (platform.includes('mac') || ua.includes('macintosh') || ua.includes('mac os')) {
    return 'macos';
  }
  if (platform.includes('linux') || platform.includes('x11') || ua.includes('linux')) {
    return 'linux';
  }
  return 'other';
}

function detectLinuxDistro(): DetectedLinuxDistro {
  if (typeof navigator === 'undefined') return 'unknown';
  const ua = (navigator.userAgent || '').toLowerCase();
  if (/fedora|rhel|red hat|centos|rocky|almalinux|opensuse|suse/.test(ua)) {
    return 'rpm';
  }
  if (/ubuntu|debian|linuxmint|mint|pop!_os|elementary|zorin/.test(ua)) {
    return 'deb';
  }
  return 'unknown';
}

const primaryConfig = computed(() => {
  const r = release.value;
  if (detectedPlatform.value === 'android') {
    return {
      title: 'Get NotallyX on Google Play Store',
      href: GOOGLE_PLAY_URL,
      opensMenu: false,
      isDirect: false,
      external: true,
    };
  }
  if (detectedPlatform.value === 'windows') {
    return {
      title: `Download ${r.windowsMsi.name}`,
      href: r.resolvedFromApi ? r.windowsMsi.url : r.releaseUrl,
      opensMenu: false,
      isDirect: r.resolvedFromApi,
      external: !r.resolvedFromApi,
    };
  }
  if (detectedPlatform.value === 'macos') {
    return {
      title: 'Choose macOS installer (Apple Silicon or Intel)',
      href: withBase('/quickstart/installation#macos'),
      opensMenu: true,
      isDirect: false,
      external: false,
    };
  }
  if (detectedPlatform.value === 'linux') {
    return {
      title: 'Choose Linux package (.deb or .rpm)',
      href: withBase('/quickstart/installation#linux'),
      opensMenu: true,
      isDirect: false,
      external: false,
    };
  }
  return {
    title: 'View all NotallyX installation options',
    href: withBase('/quickstart/installation'),
    opensMenu: false,
    isDirect: false,
    external: false,
  };
});

const allOptions = computed<DownloadOption[]>(() => {
  const r = release.value;
  const direct = r.resolvedFromApi;
  const p = detectedPlatform.value;
  const isLinux = p === 'linux';
  const distro = detectedLinuxDistro.value;

  const items: DownloadOption[] = [
    {
      id: 'android-play',
      platform: 'android',
      label: 'Android — Google Play Store',
      detail: 'Recommended for most Android devices',
      href: GOOGLE_PLAY_URL,
      isDirect: false,
      external: true,
      recommended: p === 'android',
    },
    {
      id: 'android-fdroid',
      platform: 'android',
      label: 'Android — F-Droid',
      detail: 'Open-source app repository',
      href: FDROID_URL,
      isDirect: false,
      external: true,
    },
    {
      id: 'android-izzy',
      platform: 'android',
      label: 'Android — IzzyOnDroid',
      detail: 'Fast-updating F-Droid compatible repo',
      href: IZZYONDROID_URL,
      isDirect: false,
      external: true,
    },
    {
      id: 'android-apk',
      platform: 'android',
      label: 'Android — Direct APK',
      detail: r.androidApk.name,
      href: direct ? r.androidApk.url : r.releaseUrl,
      isDirect: direct,
      external: !direct,
    },
    {
      id: 'windows-msi',
      platform: 'windows',
      label: 'Windows — Installer',
      detail: 'x64 .msi',
      href: direct ? r.windowsMsi.url : r.releaseUrl,
      isDirect: direct,
      external: !direct,
      recommended: p === 'windows',
    },
    {
      id: 'macos-arm64',
      platform: 'macos',
      label: 'macOS — Apple Silicon',
      detail: 'arm64 .dmg (M1 / M2 / M3 / M4)',
      href: direct ? r.macosArm64Dmg.url : r.releaseUrl,
      isDirect: direct,
      external: !direct,
      recommended: p === 'macos',
    },
    {
      id: 'macos-x64',
      platform: 'macos',
      label: 'macOS — Intel',
      detail: 'x64 .dmg',
      href: direct ? r.macosX64Dmg.url : r.releaseUrl,
      isDirect: direct,
      external: !direct,
    },
    {
      id: 'linux-deb',
      platform: 'linux',
      label: 'Linux — Debian / Ubuntu',
      detail: 'amd64 .deb',
      href: direct ? r.linuxDeb.url : r.releaseUrl,
      isDirect: direct,
      external: !direct,
      recommended: isLinux && (distro === 'deb' || distro === 'unknown'),
    },
    {
      id: 'linux-rpm',
      platform: 'linux',
      label: 'Linux — Fedora / RHEL / openSUSE',
      detail: 'x86_64 .rpm',
      href: direct ? r.linuxRpm.url : r.releaseUrl,
      isDirect: direct,
      external: !direct,
      recommended: isLinux && (distro === 'rpm' || distro === 'unknown'),
    },
  ];

  if (p !== 'other') {
    return [
      ...items.filter((i) => i.platform === p),
      ...items.filter((i) => i.platform !== p),
    ];
  }
  return items;
});

function onPrimaryClick(event: MouseEvent) {
  if (primaryConfig.value.opensMenu) {
    event.preventDefault();
    menuOpen.value = !menuOpen.value;
  } else {
    menuOpen.value = false;
  }
}

function toggleMenu() {
  menuOpen.value = !menuOpen.value;
}

function closeMenu() {
  menuOpen.value = false;
}

function onDocumentClick(event: MouseEvent) {
  if (!menuOpen.value || !rootRef.value) return;
  if (!rootRef.value.contains(event.target as Node)) {
    menuOpen.value = false;
  }
}

function onDocumentKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && menuOpen.value) {
    menuOpen.value = false;
  }
}

onMounted(() => {
  detectedPlatform.value = detectClientPlatform();
  if (detectedPlatform.value === 'linux') {
    detectedLinuxDistro.value = detectLinuxDistro();
  }
  refresh();
  document.addEventListener('click', onDocumentClick);
  document.addEventListener('keydown', onDocumentKeydown);
});

onBeforeUnmount(() => {
  document.removeEventListener('click', onDocumentClick);
  document.removeEventListener('keydown', onDocumentKeydown);
});
</script>

<template>
  <div ref="rootRef" class="smart-download">
    <div class="smart-download-group">
      <a
        class="smart-download-primary"
        :href="primaryConfig.href"
        :title="primaryConfig.title"
        :download="primaryConfig.isDirect ? '' : undefined"
        :target="primaryConfig.external ? '_blank' : undefined"
        :rel="primaryConfig.external ? 'noopener noreferrer' : undefined"
        :aria-expanded="primaryConfig.opensMenu ? menuOpen : undefined"
        @click="onPrimaryClick"
      >
        <svg class="smart-download-icon" viewBox="0 0 24 24" width="15" height="15" aria-hidden="true">
          <path
            fill="currentColor"
            d="M12 15.575q-.2 0-.375-.062T11.3 15.3l-3.6-3.6q-.3-.3-.288-.7t.288-.7q.3-.3.713-.312t.712.287L11 12.15V5q0-.425.288-.712T12 4t.713.288T13 5v7.15l1.875-1.875q.3-.3.713-.288t.712.313q.275.3.288.7t-.288.7l-3.6 3.6q-.15.15-.325.213t-.375.062M6 20q-.825 0-1.412-.587T4 18v-2q0-.425.288-.712T5 15t.713.288T6 16v2h12v-2q0-.425.288-.712T19 15t.713.288T20 16v2q0 .825-.587 1.413T18 20z"
          />
        </svg>
        <span class="smart-download-label">Download</span>
      </a>
      <button
        type="button"
        class="smart-download-caret"
        aria-label="Choose download platform"
        aria-haspopup="menu"
        :aria-expanded="menuOpen"
        @click="toggleMenu"
      >
        <svg
          class="smart-download-chevron"
          :class="{ open: menuOpen }"
          viewBox="0 0 20 20"
          width="14"
          height="14"
          aria-hidden="true"
        >
          <path
            fill="currentColor"
            d="M5.23 7.21a.75.75 0 0 1 1.06.02L10 11.168l3.71-3.938a.75.75 0 1 1 1.08 1.04l-4.25 4.5a.75.75 0 0 1-1.08 0l-4.25-4.5a.75.75 0 0 1 .02-1.06Z"
          />
        </svg>
      </button>
    </div>

    <div v-if="menuOpen" class="smart-download-menu" role="menu">
      <div class="smart-download-header">
        <span>Download NotallyX</span>
        <span v-if="release.tagName" class="smart-download-version">{{ release.tagName }}</span>
      </div>

      <div class="smart-download-list">
        <a
          v-for="opt in allOptions"
          :key="opt.id"
          class="smart-download-item"
          :class="{ recommended: Boolean(opt.recommended) }"
          :href="opt.href"
          :download="opt.isDirect ? '' : undefined"
          :target="opt.external ? '_blank' : undefined"
          :rel="opt.external ? 'noopener noreferrer' : undefined"
          role="menuitem"
          @click="closeMenu"
        >
          <span class="smart-download-item-row">
            <span class="smart-download-item-label">{{ opt.label }}</span>
            <span v-if="opt.recommended" class="smart-download-recommended-badge">Recommended</span>
          </span>
          <span class="smart-download-item-detail">{{ opt.detail }}</span>
        </a>
      </div>

      <div class="smart-download-divider" />

      <a
        class="smart-download-footer-link"
        :href="withBase('/quickstart/installation')"
        role="menuitem"
        @click="closeMenu"
      >
        Show all Installation Options
      </a>
      <a
        class="smart-download-footer-link"
        :href="release.releaseUrl"
        target="_blank"
        rel="noopener noreferrer"
        role="menuitem"
        @click="closeMenu"
      >
        All Releases on GitHub ↗
      </a>
    </div>
  </div>
</template>

<style scoped>
.smart-download {
  position: relative;
  display: inline-flex;
  align-items: center;
}

.smart-download-group {
  display: inline-flex;
  align-items: stretch;
  border-radius: 20px;
  overflow: hidden;
  border: 1px solid var(--vp-button-brand-border);
  background-color: var(--vp-button-brand-bg);
}

.smart-download-primary,
.smart-download-caret {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 34px;
  color: var(--vp-button-brand-text);
  background: transparent;
  font-size: 13px;
  font-weight: 600;
  line-height: 1;
  text-decoration: none;
  cursor: pointer;
  transition: background-color 0.2s ease, color 0.2s ease;
}

.smart-download-primary {
  gap: 6px;
  padding: 0 11px 0 13px;
  white-space: nowrap;
}

.smart-download-caret {
  padding: 0 10px 0 7px;
  border: none;
  border-left: 1px solid rgba(255, 255, 255, 0.22);
}

.dark .smart-download-caret {
  border-left-color: rgba(0, 0, 0, 0.22);
}

.smart-download-primary:hover,
.smart-download-caret:hover {
  background-color: var(--vp-button-brand-hover-bg);
  color: var(--vp-button-brand-hover-text);
}

.smart-download-icon {
  flex-shrink: 0;
}

.smart-download-chevron {
  transition: transform 0.15s ease;
}

.smart-download-chevron.open {
  transform: rotate(180deg);
}

.smart-download-menu {
  position: absolute;
  top: calc(100% + 8px);
  left: 0;
  min-width: 340px;
  max-width: min(400px, calc(100vw - 24px));
  padding: 8px;
  border-radius: 12px;
  border: 1px solid var(--vp-c-divider);
  background-color: var(--vp-c-bg-elv);
  box-shadow: var(--vp-shadow-3);
  z-index: 60;
}

@media (max-width: 767px) {
  .smart-download-menu {
    left: auto;
    right: 0;
    min-width: 280px;
  }
}

.smart-download-list {
  max-height: 55vh;
  overflow-y: auto;
}

.smart-download-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 4px 10px 8px;
  font-size: 12px;
  font-weight: 600;
  color: var(--vp-c-text-2);
}

.smart-download-version {
  padding: 2px 7px;
  border-radius: 9999px;
  font-size: 11px;
  font-weight: 600;
  background: var(--vp-c-brand-soft);
  color: var(--vp-c-brand-1);
}

.smart-download-item {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 8px 10px;
  margin-bottom: 2px;
  border-radius: 8px;
  border: 1px solid transparent;
  text-decoration: none;
  transition: background-color 0.15s ease, border-color 0.15s ease;
}

.smart-download-item:hover {
  background-color: var(--vp-c-default-soft);
}

.smart-download-item.recommended {
  background-color: var(--vp-c-brand-soft);
  border-color: var(--vp-badge-info-border);
}

.smart-download-item.recommended .smart-download-item-label {
  color: var(--vp-c-brand-1);
}

.smart-download-item.recommended:hover {
  border-color: var(--vp-c-brand-1);
}

.smart-download-item-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.smart-download-recommended-badge {
  flex-shrink: 0;
  padding: 1px 6px;
  border-radius: 9999px;
  font-size: 10px;
  font-weight: 600;
  background: var(--vp-c-brand-1);
  color: var(--vp-button-brand-text);
}

.smart-download-item-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--vp-c-text-1);
  line-height: 1.3;
}

.smart-download-item-detail {
  font-size: 11.5px;
  color: var(--vp-c-text-2);
  line-height: 1.2;
}

.smart-download-divider {
  height: 1px;
  margin: 6px 4px;
  background-color: var(--vp-c-divider);
}

.smart-download-footer-link {
  display: block;
  padding: 7px 10px;
  border-radius: 8px;
  font-size: 12.5px;
  font-weight: 500;
  color: var(--vp-c-text-2);
  text-decoration: none;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.smart-download-footer-link:hover {
  background-color: var(--vp-c-default-soft);
  color: var(--vp-c-brand-1);
}
</style>

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { defineConfig } from 'vitepress';

const base = process.env.GITHUB_PAGES ? '/NotallyX/' : '/';
const __dirname = path.dirname(fileURLToPath(import.meta.url));
const gradlePropsPath = path.resolve(__dirname, '../../gradle.properties');
const appVersionMatch = fs.existsSync(gradlePropsPath)
  ? fs.readFileSync(gradlePropsPath, 'utf-8').match(/^app\.versionName\s*=\s*(.+)$/m)
  : null;
const appVersion = appVersionMatch ? appVersionMatch[1].trim() : '1.0.0';

const kofiSvg =
  '<svg role="img" viewBox="0 0 24 24" xmlns="http://www.w3.org/2000/svg"><title>Ko-fi</title><path fill="currentColor" d="M23.881 8.948c-.773-4.085-4.859-4.593-4.859-4.593H.723c-.604 0-.679.798-.679.798s-.082 7.324-.022 11.822c.164 2.424 2.586 2.672 2.586 2.672s8.267-.023 11.966-.049c2.438-.426 2.683-2.566 2.658-3.734 4.352.24 7.422-2.831 6.649-6.916zm-11.062 3.511c-1.246 1.453-4.011 3.976-4.011 3.976s-.121.119-.31.023c-.076-.057-.108-.09-.108-.09-.443-.441-3.368-3.049-4.034-3.954-.709-.965-1.041-2.7-.091-3.71.951-1.01 3.005-1.086 4.363.407 0 0 1.565-1.782 3.468-.963 1.904.82 1.832 3.011.723 4.311zm6.173.478c-.928.116-1.682.028-1.682.028V7.284h1.77s1.971.551 1.971 2.638c0 1.913-.985 2.667-2.059 3.015z"/></svg>';

export default defineConfig({
  title: 'NotallyX',
  description: 'Minimalistic, privacy-first open-source notes app for Android and Desktop',
  base,
  cleanUrls: true,
  vite: {
    define: {
      __NOTALLYX_APP_VERSION__: JSON.stringify(appVersion),
    },
  },

  head: [
    ['link', { rel: 'icon', href: `${base}logo.png`, type: 'image/png' }],
    ['link', { rel: 'alternate icon', href: `${base}favicon.ico` }],
    ['meta', { name: 'theme-color', content: '#7285d0' }],
    ['meta', { property: 'og:image', content: `${base}img/featureGraphic.png` }],
  ],

  themeConfig: {
    logo: '/logo.png',
    siteTitle: 'NotallyX',
    appearance: 'dark',

    nav: [
      {
        text: 'Quickstart',
        items: [
          { text: 'Installation', link: '/quickstart/installation' },
          { text: 'Quick Start', link: '/quickstart/quick-start' },
          { text: 'Import from Other Apps', link: '/quickstart/import-other-apps' },
        ],
        activeMatch: '/quickstart/',
      },
      {
        text: 'Features',
        items: [
          {
            text: 'Notes & Editing',
            items: [
              { text: 'Rich Text Formatting', link: '/features/rich-text' },
              { text: 'Task Lists & Subtasks', link: '/features/task-lists' },
              { text: 'Customizing Edit Actions', link: '/features/edit-actions' },
            ],
          },
          {
            text: 'Organization & Alerts',
            items: [
              { text: 'Labels & Organization', link: '/features/labels' },
              { text: 'Reminders', link: '/features/reminders' },
            ],
          },
        ],
        activeMatch: '/features/',
      },
      {
        text: 'Sync & Backups',
        items: [
          { text: 'Cross-Device Sync (WebDAV & Local)', link: '/sync-backups/sync' },
          { text: 'Backups & Restore', link: '/sync-backups/backups' },
        ],
        activeMatch: '/sync-backups/',
      },
      {
        text: 'Settings',
        items: [
          { text: 'Application Settings', link: '/settings/settings' },
          { text: 'Security & Privacy', link: '/settings/security-privacy' },
          {
            text: 'About',
            items: [
              { text: 'FAQ', link: '/settings/about/faq' },
              { text: 'Contributing', link: '/settings/about/contributing' },
              { text: 'Desktop Architecture (KMP)', link: '/settings/about/kmp-desktop' },
            ],
          },
        ],
        activeMatch: '/settings/',
      },
    ],

    sidebar: {
      '/quickstart/': [
        {
          text: 'Quickstart',
          items: [
            { text: 'Installation', link: '/quickstart/installation' },
            { text: 'Quick Start', link: '/quickstart/quick-start' },
            { text: 'Import from Other Apps', link: '/quickstart/import-other-apps' },
          ],
        },
      ],
      '/features/': [
        {
          text: 'Notes & Editing',
          collapsed: false,
          items: [
            { text: 'Rich Text Formatting', link: '/features/rich-text' },
            { text: 'Task Lists & Subtasks', link: '/features/task-lists' },
            { text: 'Customizing Edit Actions', link: '/features/edit-actions' },
          ],
        },
        {
          text: 'Organization & Alerts',
          collapsed: false,
          items: [
            { text: 'Labels & Organization', link: '/features/labels' },
            { text: 'Reminders', link: '/features/reminders' },
          ],
        },
      ],
      '/sync-backups/': [
        {
          text: 'Sync & Backups',
          collapsed: false,
          items: [
            { text: 'Cross-Device Sync', link: '/sync-backups/sync' },
            { text: 'Backups & Restore', link: '/sync-backups/backups' },
          ],
        },
      ],
      '/settings/': [
        {
          text: 'Settings & Privacy',
          collapsed: false,
          items: [
            { text: 'Application Settings', link: '/settings/settings' },
            { text: 'Security & Privacy', link: '/settings/security-privacy' },
          ],
        },
        {
          text: 'About',
          collapsed: false,
          items: [
            { text: 'FAQ', link: '/settings/about/faq' },
            { text: 'Contributing', link: '/settings/about/contributing' },
            { text: 'Desktop Architecture (KMP)', link: '/settings/about/kmp-desktop' },
          ],
        },
      ],
    },

    search: {
      provider: 'local',
      options: {
        detailedView: true,
        miniSearch: {
          searchOptions: {
            fuzzy: 0.2,
            prefix: true,
            boost: { title: 4, heading: 2, content: 1 },
          },
        },
      },
    },

    editLink: {
      pattern: 'https://github.com/Crustack/NotallyX/edit/main/documentation/:path',
      text: 'Edit this page on GitHub',
    },

    socialLinks: [
      { icon: { svg: kofiSvg }, link: 'https://ko-fi.com/crustack', ariaLabel: 'Support on Ko-fi' },
      { icon: 'github', link: 'https://github.com/Crustack/NotallyX', ariaLabel: 'GitHub Repository' },
    ],

    footer: {
      message: 'Released under the GPL-3.0 License',
      copyright: 'Copyright © NotallyX Contributors',
    },
  },
});

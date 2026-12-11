import DefaultTheme from 'vitepress/theme';
import { h } from 'vue';
import ThemedScreenshot from './components/ThemedScreenshot.vue';
import SmartDownloadButton from './components/SmartDownloadButton.vue';
import InstallCommand from './components/InstallCommand.vue';
import HeroPhoneShowcase from './components/HeroPhoneShowcase.vue';
import './custom.css';

function scrollActiveSidebarItem(behavior: ScrollBehavior = 'smooth') {
  if (typeof window === 'undefined') return;

  setTimeout(() => {
    const sidebar = document.querySelector<HTMLElement>('.VPSidebar');
    const activeLink = document.querySelector<HTMLElement>(
      '.VPSidebar .VPSidebarItem.is-active > .item .link'
    );

    if (!sidebar || !activeLink) return;

    const sidebarRect = sidebar.getBoundingClientRect();
    const linkRect = activeLink.getBoundingClientRect();

    const isOutOfView =
      linkRect.top < sidebarRect.top + 80 || linkRect.bottom > sidebarRect.bottom - 40;

    if (isOutOfView) {
      activeLink.scrollIntoView({
        behavior,
        block: 'center',
      });
    }
  }, 120);
}

export default {
  extends: DefaultTheme,
  enhanceApp({ app, router }) {
    app.component('ThemedScreenshot', ThemedScreenshot);
    app.component('InstallCommand', InstallCommand);

    if (typeof window !== 'undefined') {
      scrollActiveSidebarItem('instant');

      const prevAfterRouteChange = router.onAfterRouteChange;
      router.onAfterRouteChange = (to) => {
        prevAfterRouteChange?.(to);
        scrollActiveSidebarItem('smooth');
      };

      if (!(window as any).__notallyx_nav_listener_registered) {
        (window as any).__notallyx_nav_listener_registered = true;

        window.addEventListener(
          'click',
          (e) => {
            const target = e.target as HTMLElement | null;
            if (!target) return;

            const navGroupBtn = target.closest('.VPNavBarMenuGroup > .button');
            if (!navGroupBtn) return;

            const groupEl = navGroupBtn.closest('.VPNavBarMenuGroup');
            if (!groupEl) return;

            const firstLink = groupEl.querySelector<HTMLAnchorElement>('.menu a[href]');
            if (!firstLink) return;

            const url = firstLink.getAttribute('href');
            if (!url) return;

            if (e.metaKey || e.ctrlKey || e.shiftKey) {
              window.open(url, '_blank');
              return;
            }

            e.preventDefault();
            e.stopPropagation();

            (navGroupBtn as HTMLElement).blur();
            router.go(url);
          },
          true
        );
      }
    }
  },
  Layout() {
    return h(DefaultTheme.Layout, null, {
      'home-hero-image': () => h(HeroPhoneShowcase),
      'nav-bar-content-before': () =>
        h('div', { class: 'nav-search-cta' }, [h(SmartDownloadButton)]),
    });
  },
};

import { Capacitor, registerPlugin, type PluginListenerHandle } from '@capacitor/core';

// Android app only: distance from the status bar / navigation bar and status bar icon colour.
interface Insets { top: number; bottom: number }
interface PlanBars {
  getInsets(): Promise<Insets>;
  /** dark = light icons on a dark bar; nav is the bottom bar */
  setStyle(o: { dark: boolean; navDark: boolean }): Promise<void>;
  addListener(event: 'insets', cb: (i: Insets) => void): Promise<PluginListenerHandle>;
}

const Bars = registerPlugin<PlanBars>('PlanBars');

export function initNative() {
  if (!Capacitor.isNativePlatform()) return;
  const root = document.documentElement;
  root.classList.add('native');
  const apply = (i: Insets) => {
    if (!i) return;
    root.style.setProperty('--native-top', `${Math.round(i.top)}px`);
    root.style.setProperty('--native-bottom', `${Math.round(i.bottom)}px`);
  };
  Bars.getInsets().then(apply).catch(() => {});
  Bars.addListener('insets', apply).catch(() => {});
  const sync = () => {
    const { theme, style, part } = root.dataset;
    const navDark = theme === 'dark';
    // The top bar lies on the coloured header: navy, or the sky of the green style (bright by day).
    const dark = navDark || style !== 'zielen' || part === 'night';
    Bars.setStyle({ dark, navDark }).catch(() => {});
  };
  sync();
  new MutationObserver(sync).observe(root, { attributes: true, attributeFilter: ['data-theme', 'data-style', 'data-part'] });
}

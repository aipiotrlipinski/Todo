import { useEffect, useState } from 'react';

export type ThemePref = 'system' | 'light' | 'dark';
export type StyleName = 'granat' | 'zielen';
export type DayPart = 'morning' | 'day' | 'evening' | 'night';

export const STYLES: { value: StyleName; label: string; name: string }[] = [
  { value: 'granat', label: 'Granat', name: 'Granat i koniak' },
  { value: 'zielen', label: 'Zieleń', name: 'Butelkowa zieleń' },
];

const KEY = 'plan.theme';
const STYLE_KEY = 'plan.style';

function read(key: string): string | null {
  try {
    return localStorage.getItem(key);
  } catch {
    return null;
  }
}

function save(key: string, value: string | null) {
  try {
    if (value === null) localStorage.removeItem(key);
    else localStorage.setItem(key, value);
  } catch {
    /* storage blocked — the choice still applies for this session */
  }
}

function readPref(): ThemePref {
  const v = read(KEY);
  return v === 'light' || v === 'dark' ? v : 'system';
}

function systemDark(): boolean {
  return typeof window !== 'undefined' && !!window.matchMedia?.('(prefers-color-scheme: dark)').matches;
}

/** Which landscape the green header shows. Keep in step with the script in index.html. */
export function dayPart(hour: number): DayPart {
  if (hour >= 4 && hour < 10) return 'morning';
  if (hour >= 10 && hour < 16) return 'day';
  if (hour >= 16 && hour < 21) return 'evening';
  return 'night';
}

export interface Theme {
  pref: ThemePref;
  resolved: 'light' | 'dark';
  choose: (p: ThemePref) => void;
  style: StyleName;
  chooseStyle: (s: StyleName) => void;
}

/** Light/dark follows the system until the person picks one; the colour style is a separate choice. Both are remembered. */
export function useTheme(hour: number): Theme {
  const [pref, setPref] = useState<ThemePref>(readPref);
  const [style, setStyle] = useState<StyleName>(() => (read(STYLE_KEY) === 'zielen' ? 'zielen' : 'granat'));
  const [sysDark, setSysDark] = useState(systemDark);

  useEffect(() => {
    const mq = window.matchMedia?.('(prefers-color-scheme: dark)');
    if (!mq) return;
    const on = () => setSysDark(mq.matches);
    mq.addEventListener('change', on);
    return () => mq.removeEventListener('change', on);
  }, []);

  const resolved: 'light' | 'dark' = pref === 'system' ? (sysDark ? 'dark' : 'light') : pref;
  const part = dayPart(hour);

  useEffect(() => {
    const d = document.documentElement.dataset;
    d.theme = resolved;
    d.style = style;
    d.part = part;
  }, [resolved, style, part]);

  return {
    pref,
    resolved,
    choose: (p) => {
      setPref(p);
      save(KEY, p === 'system' ? null : p);
    },
    style,
    chooseStyle: (s) => {
      setStyle(s);
      save(STYLE_KEY, s);
    },
  };
}

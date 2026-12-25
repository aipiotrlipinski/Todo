// Project and goal colours: deep, classic tones that work in both styles and carry white text.
export const PROJECT_COLORS = ['#1f5fae', '#1b6a54', '#935407', '#8e2b4c', '#673b7c', '#2a6f82', '#6b5433', '#56617c'];

/** The first version's bright colours → the matching deep tone. Saved data is not touched, only how it looks. */
const OLD: Record<string, string> = {
  '#6d4aff': '#673b7c',
  '#1f9d6b': '#1b6a54',
  '#e07b12': '#935407',
  '#2f7be5': '#1f5fae',
  '#d6457a': '#8e2b4c',
  '#8a6b2e': '#6b5433',
  '#4b9db0': '#2a6f82',
  '#7b8494': '#56617c',
};

/** Contrast of a #rrggbb colour with white text (WCAG). */
export function contrastWithWhite(hex: string): number {
  const lin = [1, 3, 5].map((i) => {
    const v = parseInt(hex.slice(i, i + 2), 16) / 255;
    return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4;
  });
  return 1.05 / (0.2126 * lin[0] + 0.7152 * lin[1] + 0.0722 * lin[2] + 0.05);
}

/** Colour to show for a saved one; anything too light (e.g. imported from Todoist) is darkened until white text is readable. */
export function tone(color: string): string {
  const c = color.toLowerCase();
  if (OLD[c]) return OLD[c];
  if (!/^#[0-9a-f]{6}$/.test(c)) return color;
  let out = c;
  while (contrastWithWhite(out) < 4.5) {
    out = '#' + [1, 3, 5].map((i) => Math.floor(parseInt(out.slice(i, i + 2), 16) * 0.94).toString(16).padStart(2, '0')).join('');
  }
  return out;
}

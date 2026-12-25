import { describe, expect, it } from 'vitest';
import { contrastWithWhite, PROJECT_COLORS, tone } from './palette';

describe('kolory projektów', () => {
  it('biały tekst jest czytelny na każdym kolorze', () => {
    for (const c of PROJECT_COLORS) expect(contrastWithWhite(c)).toBeGreaterThanOrEqual(4.5);
  });
  it('stare kolory dostają odpowiednik z nowej palety, każdy inny', () => {
    const old = ['#6D4AFF', '#1F9D6B', '#E07B12', '#2F7BE5', '#D6457A', '#8A6B2E', '#4B9DB0', '#7B8494'].map(tone);
    expect(new Set(old).size).toBe(8);
    old.forEach((c) => expect(PROJECT_COLORS).toContain(c));
  });
  it('nowe kolory zostają bez zmian, zbyt jasne są przyciemniane', () => {
    PROJECT_COLORS.forEach((c) => expect(tone(c)).toBe(c));
    expect(contrastWithWhite(tone('#ffe45c'))).toBeGreaterThanOrEqual(4.5);
    expect(contrastWithWhite(tone('#ffffff'))).toBeGreaterThanOrEqual(4.5);
  });
});

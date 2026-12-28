import { DOCUMENT } from '@angular/common';
import { Injectable, inject, signal } from '@angular/core';

export type ThemePreference = 'system' | 'light' | 'dark';

const STORAGE_KEY = 'stockpulse.theme';
const THEME_CLASSES: Record<Exclude<ThemePreference, 'system'>, string> = {
  light: 'theme-light',
  dark: 'theme-dark',
};

/**
 * Light / dark theme switch. The styles follow the CSS `color-scheme` of the
 * root element: "system" leaves it to the operating system, the other two
 * force it with a class. The choice is remembered per browser.
 */
@Injectable({ providedIn: 'root' })
export class ThemeService {
  private readonly root = inject(DOCUMENT).documentElement;
  private readonly _preference = signal<ThemePreference>(readStored());

  readonly preference = this._preference.asReadonly();

  constructor() {
    this.apply(this._preference());
  }

  set(preference: ThemePreference): void {
    this._preference.set(preference);
    this.apply(preference);
    try {
      localStorage.setItem(STORAGE_KEY, preference);
    } catch {
      // Storage can be blocked (private mode, policy); the theme still applies for this visit.
    }
  }

  private apply(preference: ThemePreference): void {
    this.root.classList.remove(...Object.values(THEME_CLASSES));
    if (preference !== 'system') {
      this.root.classList.add(THEME_CLASSES[preference]);
    }
  }
}

function readStored(): ThemePreference {
  try {
    const stored = localStorage.getItem(STORAGE_KEY);
    return stored === 'light' || stored === 'dark' ? stored : 'system';
  } catch {
    return 'system';
  }
}

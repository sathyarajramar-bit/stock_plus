import { TestBed } from '@angular/core/testing';
import { beforeEach, describe, expect, it } from 'vitest';
import { ThemeService } from './theme.service';

describe('ThemeService', () => {
  const root = document.documentElement;

  beforeEach(() => {
    localStorage.clear();
    root.className = '';
    TestBed.resetTestingModule();
  });

  it('follows the device when nothing was chosen', () => {
    const service = TestBed.inject(ThemeService);

    expect(service.preference()).toBe('system');
    expect(root.classList.contains('theme-light')).toBe(false);
    expect(root.classList.contains('theme-dark')).toBe(false);
  });

  it('applies and remembers a chosen theme', () => {
    TestBed.inject(ThemeService).set('dark');

    expect(root.classList.contains('theme-dark')).toBe(true);
    expect(localStorage.getItem('stockpulse.theme')).toBe('dark');
  });

  it('restores the remembered theme on the next visit', () => {
    localStorage.setItem('stockpulse.theme', 'light');

    const service = TestBed.inject(ThemeService);

    expect(service.preference()).toBe('light');
    expect(root.classList.contains('theme-light')).toBe(true);
  });

  it('removes the forced theme when switching back to the device setting', () => {
    const service = TestBed.inject(ThemeService);
    service.set('dark');
    service.set('system');

    expect(root.classList.contains('theme-dark')).toBe(false);
    expect(root.classList.contains('theme-light')).toBe(false);
  });

  it('ignores an unrecognised stored value', () => {
    localStorage.setItem('stockpulse.theme', 'neon');

    expect(TestBed.inject(ThemeService).preference()).toBe('system');
  });
});

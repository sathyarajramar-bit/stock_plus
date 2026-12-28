import { describe, expect, it } from 'vitest';
import { safeReturnUrl } from './auth.guards';

describe('safeReturnUrl', () => {
  it('keeps a path inside the application', () => {
    expect(safeReturnUrl('/admin/users?page=2')).toBe('/admin/users?page=2');
  });

  it.each([
    ['another site', 'https://evil.example/login'],
    ['a protocol-relative address', '//evil.example'],
    ['a backslash trick', '/\\evil.example'],
    ['a script address', 'javascript:alert(1)'],
    ['a relative path', 'profile'],
    ['nothing', null],
    ['an empty value', ''],
  ])('falls back to the home page for %s', (_name, candidate) => {
    expect(safeReturnUrl(candidate)).toBe('/');
  });
});

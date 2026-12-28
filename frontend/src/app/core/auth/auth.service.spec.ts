import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { apiErrorInterceptor } from '../api/api-error.interceptor';
import { AuthSession, User } from './auth.models';
import { AuthService } from './auth.service';

/** Marks that this browser has signed in. The refresh token itself is a cookie the page cannot read. */
const HINT_KEY = 'stockpulse.session';
const COOKIE_HEADER = 'X-Refresh-Token-Transport';

const user: User = {
  id: 7,
  email: 'asha@example.com',
  fullName: 'Asha Rao',
  roles: ['USER'],
  enabled: true,
  createdAt: '2026-01-05T04:00:00Z',
  lastLoginAt: null,
};

function session(accessToken: string, overrides: Partial<User> = {}): { success: true; data: AuthSession } {
  return {
    success: true,
    data: { accessToken, tokenType: 'Bearer', expiresIn: 900, user: { ...user, ...overrides } },
  };
}

const tokenInvalid = { success: false, error: { code: 'TOKEN_INVALID', message: 'Sign in again' } };

describe('AuthService', () => {
  let auth: AuthService;
  let http: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([apiErrorInterceptor])), provideHttpClientTesting()],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('starts signed out', () => {
    expect(auth.isAuthenticated()).toBe(false);
    expect(auth.getAccessToken()).toBeNull();
  });

  it('signs in: asks for the refresh token as a cookie and keeps no token in storage', async () => {
    const result = firstValueFrom(auth.login('asha@example.com', 'secret-1'));

    const request = http.expectOne('/api/v1/auth/login');
    expect(request.request.body).toEqual({ email: 'asha@example.com', password: 'secret-1' });
    expect(request.request.headers.get(COOKIE_HEADER)).toBe('cookie');
    request.flush(session('access-1'));

    expect((await result).email).toBe('asha@example.com');
    expect(auth.isAuthenticated()).toBe(true);
    expect(auth.isAdmin()).toBe(false);
    expect(auth.getAccessToken()).toBe('access-1');
    expect(localStorage.getItem(HINT_KEY)).toBe('1');
    expect(JSON.stringify({ ...localStorage })).not.toContain('access-1');
  });

  it('recognises an administrator', () => {
    auth.register({ email: 'a@b.co', password: 'secret-12', fullName: 'A' }).subscribe();
    http.expectOne('/api/v1/auth/register').flush(session('access-1', { roles: ['ADMIN', 'USER'] }));

    expect(auth.isAdmin()).toBe(true);
  });

  it('a failed sign-in leaves the user signed out', async () => {
    const result = firstValueFrom(auth.login('asha@example.com', 'wrong'));

    http
      .expectOne('/api/v1/auth/login')
      .flush(
        { success: false, error: { code: 'INVALID_CREDENTIALS', message: 'Invalid email or password.' } },
        { status: 401, statusText: 'Unauthorized' },
      );

    await expect(result).rejects.toMatchObject({ code: 'INVALID_CREDENTIALS' });
    expect(auth.isAuthenticated()).toBe(false);
    expect(localStorage.getItem(HINT_KEY)).toBeNull();
  });

  it('restores the previous session at start-up from the cookie', async () => {
    localStorage.setItem(HINT_KEY, '1');

    const restored = firstValueFrom(auth.restoreSession());
    const request = http.expectOne('/api/v1/auth/refresh');
    expect(request.request.body).toEqual({});
    expect(request.request.headers.get(COOKIE_HEADER)).toBe('cookie');
    request.flush(session('access-2'));
    await restored;

    expect(auth.isAuthenticated()).toBe(true);
    expect(auth.getAccessToken()).toBe('access-2');
    expect(localStorage.getItem(HINT_KEY)).toBe('1');
  });

  it('does not call the server at start-up when this browser never signed in', async () => {
    await firstValueFrom(auth.restoreSession());

    http.expectNone('/api/v1/auth/refresh');
    expect(auth.isAuthenticated()).toBe(false);
  });

  it('a rejected refresh token ends the session without failing start-up', async () => {
    localStorage.setItem(HINT_KEY, '1');

    const restored = firstValueFrom(auth.restoreSession());
    http.expectOne('/api/v1/auth/refresh').flush(tokenInvalid, { status: 401, statusText: 'Unauthorized' });
    // One more try, in case another tab had just replaced the cookie.
    http.expectOne('/api/v1/auth/refresh').flush(tokenInvalid, { status: 401, statusText: 'Unauthorized' });
    await restored;

    expect(auth.isAuthenticated()).toBe(false);
    expect(localStorage.getItem(HINT_KEY)).toBeNull();
  });

  it('keeps the session when the server cannot be reached', async () => {
    localStorage.setItem(HINT_KEY, '1');

    const restored = firstValueFrom(auth.restoreSession());
    http.expectOne('/api/v1/auth/refresh').error(new ProgressEvent('error'));
    await restored;

    expect(localStorage.getItem(HINT_KEY)).toBe('1');
  });

  it('shares one token exchange between simultaneous callers', async () => {
    localStorage.setItem(HINT_KEY, '1');

    const first = firstValueFrom(auth.refreshAccessToken());
    const second = firstValueFrom(auth.refreshAccessToken());
    http.expectOne('/api/v1/auth/refresh').flush(session('access-2'));

    expect(await first).toBe('access-2');
    expect(await second).toBe('access-2');
  });

  it('starts a new exchange once the previous one has finished', async () => {
    localStorage.setItem(HINT_KEY, '1');
    const first = firstValueFrom(auth.refreshAccessToken());
    http.expectOne('/api/v1/auth/refresh').flush(session('access-2'));
    await first;

    const second = firstValueFrom(auth.refreshAccessToken());
    http.expectOne('/api/v1/auth/refresh').flush(session('access-3'));

    expect(await second).toBe('access-3');
  });

  it('tries once more when another tab used the token first', async () => {
    localStorage.setItem(HINT_KEY, '1');

    const result = firstValueFrom(auth.refreshAccessToken());
    // The other tab's exchange replaced the cookie while this request was on its way.
    http.expectOne('/api/v1/auth/refresh').flush(tokenInvalid, { status: 401, statusText: 'Unauthorized' });
    http.expectOne('/api/v1/auth/refresh').flush(session('access-9'));

    expect(await result).toBe('access-9');
    expect(auth.isAuthenticated()).toBe(true);
  });

  it('signs out locally at once and tells the server', () => {
    auth.login('asha@example.com', 'secret-1').subscribe();
    http.expectOne('/api/v1/auth/login').flush(session('access-1'));

    auth.logout().subscribe();

    expect(auth.isAuthenticated()).toBe(false);
    expect(auth.getAccessToken()).toBeNull();
    expect(localStorage.getItem(HINT_KEY)).toBeNull();
    const request = http.expectOne('/api/v1/auth/logout');
    expect(request.request.headers.get(COOKIE_HEADER)).toBe('cookie');
    request.flush({ success: true });
  });

  it('sign-out succeeds even when the server call fails', async () => {
    localStorage.setItem(HINT_KEY, '1');

    const result = firstValueFrom(auth.logout(), { defaultValue: undefined });
    http.expectOne('/api/v1/auth/logout').error(new ProgressEvent('error'));

    await expect(result).resolves.toBeUndefined();
  });
});

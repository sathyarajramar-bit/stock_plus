import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { apiErrorInterceptor } from '../api/api-error.interceptor';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';

const user = {
  id: 7,
  email: 'asha@example.com',
  fullName: 'Asha Rao',
  roles: ['USER'],
  enabled: true,
  createdAt: '2026-01-05T04:00:00Z',
  lastLoginAt: null,
};
const session = (accessToken: string, refreshToken: string) => ({
  success: true,
  data: { accessToken, tokenType: 'Bearer', expiresIn: 900, refreshToken, user },
});
const unauthorized = { status: 401, statusText: 'Unauthorized' };
const tokenInvalid = { success: false, error: { code: 'TOKEN_INVALID', message: 'Sign in again' } };

describe('authInterceptor', () => {
  let client: HttpClient;
  let http: HttpTestingController;
  let auth: AuthService;
  const navigate = vi.fn().mockResolvedValue(true);

  beforeEach(() => {
    localStorage.clear();
    navigate.mockClear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([apiErrorInterceptor, authInterceptor])),
        provideHttpClientTesting(),
        { provide: Router, useValue: { navigate } },
      ],
    });
    client = TestBed.inject(HttpClient);
    http = TestBed.inject(HttpTestingController);
    auth = TestBed.inject(AuthService);
  });

  afterEach(() => http.verify());

  function signIn(): void {
    auth.login('asha@example.com', 'secret-1').subscribe();
    http.expectOne('/api/v1/auth/login').flush(session('access-1', 'refresh-1'));
  }

  it('sends the access token with API calls', () => {
    signIn();

    client.get('/api/v1/users/me').subscribe();

    const request = http.expectOne('/api/v1/users/me');
    expect(request.request.headers.get('Authorization')).toBe('Bearer access-1');
    request.flush({ success: true, data: user });
  });

  it('sends no token to the sign-in endpoints or to other sites', () => {
    signIn();

    client.post('/api/v1/auth/refresh', {}).subscribe();
    client.get('https://example.com/data').subscribe();

    expect(http.expectOne('/api/v1/auth/refresh').request.headers.has('Authorization')).toBe(false);
    expect(http.expectOne('https://example.com/data').request.headers.has('Authorization')).toBe(false);
  });

  it('refreshes an expired token and repeats the call with the new one', async () => {
    signIn();

    const result = firstValueFrom(client.get('/api/v1/users/me'));
    http.expectOne('/api/v1/users/me').flush(tokenInvalid, unauthorized);
    const refresh = http.expectOne('/api/v1/auth/refresh');
    expect(refresh.request.body).toEqual({});
    expect(refresh.request.headers.get('X-Refresh-Token-Transport')).toBe('cookie');
    refresh.flush(session('access-2', 'refresh-2'));
    const retried = http.expectOne('/api/v1/users/me');
    expect(retried.request.headers.get('Authorization')).toBe('Bearer access-2');
    retried.flush({ success: true, data: user });

    expect(await result).toEqual({ success: true, data: user });
    expect(navigate).not.toHaveBeenCalled();
  });

  it('refreshes once for several calls that fail at the same time', () => {
    signIn();

    client.get('/api/v1/users/me').subscribe();
    client.get('/api/v1/system/info').subscribe();
    http.expectOne('/api/v1/users/me').flush(tokenInvalid, unauthorized);
    http.expectOne('/api/v1/system/info').flush(tokenInvalid, unauthorized);

    http.expectOne('/api/v1/auth/refresh').flush(session('access-2', 'refresh-2'));
    http.expectOne('/api/v1/users/me').flush({ success: true });
    http.expectOne('/api/v1/system/info').flush({ success: true });
  });

  it('sends the user to sign in when the session cannot be continued', async () => {
    signIn();

    const result = firstValueFrom(client.get('/api/v1/users/me'));
    http.expectOne('/api/v1/users/me').flush(tokenInvalid, unauthorized);
    http.expectOne('/api/v1/auth/refresh').flush(tokenInvalid, unauthorized);
    // One more try, in case another tab had just replaced the cookie.
    http.expectOne('/api/v1/auth/refresh').flush(tokenInvalid, unauthorized);

    await expect(result).rejects.toMatchObject({ code: 'TOKEN_INVALID' });
    expect(auth.isAuthenticated()).toBe(false);
    expect(navigate).toHaveBeenCalledWith(['/login'], { queryParams: { reason: 'session-expired' } });
  });

  it('does not repeat a call that fails again after the refresh', async () => {
    signIn();

    const result = firstValueFrom(client.get('/api/v1/users/me'));
    http.expectOne('/api/v1/users/me').flush(tokenInvalid, unauthorized);
    http.expectOne('/api/v1/auth/refresh').flush(session('access-2', 'refresh-2'));
    http.expectOne('/api/v1/users/me').flush(tokenInvalid, unauthorized);

    await expect(result).rejects.toMatchObject({ status: 401 });
    http.expectNone('/api/v1/auth/refresh');
  });

  it('leaves a 401 alone when nobody is signed in', async () => {
    const result = firstValueFrom(client.get('/api/v1/users/me'));
    http
      .expectOne('/api/v1/users/me')
      .flush({ success: false, error: { code: 'UNAUTHORIZED', message: 'Sign in' } }, unauthorized);

    await expect(result).rejects.toMatchObject({ code: 'UNAUTHORIZED' });
    http.expectNone('/api/v1/auth/refresh');
  });
});

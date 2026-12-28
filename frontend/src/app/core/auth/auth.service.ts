import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, catchError, finalize, map, of, shareReplay, tap, throwError } from 'rxjs';
import { ApiClient } from '../api/api-client';
import { toApiException } from '../api/api-error.interceptor';
import { ApiException } from '../api/api.models';
import { AuthSession, RegisterInput, User } from './auth.models';
import { SessionHint } from './session-hint';

/** Asks the server to keep the refresh token in an HttpOnly cookie and out of every response body. */
const COOKIE_TRANSPORT = { 'X-Refresh-Token-Transport': 'cookie' };

/**
 * The signed-in user and their tokens.
 *
 * The access token is short-lived and kept in memory. The refresh token never reaches this
 * code: the server keeps it in an HttpOnly cookie that the browser sends back only to the
 * sign-in endpoints. It is exchanged for a new access token when the old one has expired or the
 * page is reloaded; each exchange replaces the cookie.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly api = inject(ApiClient);
  private readonly hint = inject(SessionHint);

  private readonly _user = signal<User | null>(null);
  private accessToken: string | null = null;
  private refreshInFlight: Observable<string> | null = null;

  readonly user = this._user.asReadonly();
  readonly isAuthenticated = computed(() => this._user() !== null);
  readonly isAdmin = computed(() => this._user()?.roles.includes('ADMIN') ?? false);

  getAccessToken(): string | null {
    return this.accessToken;
  }

  login(email: string, password: string): Observable<User> {
    return this.api
      .post<AuthSession>('auth/login', { email, password }, COOKIE_TRANSPORT)
      .pipe(map((session) => this.accept(session)));
  }

  register(input: RegisterInput): Observable<User> {
    return this.api
      .post<AuthSession>('auth/register', input, COOKIE_TRANSPORT)
      .pipe(map((session) => this.accept(session)));
  }

  /** Signs out here immediately; telling the server is best effort. */
  logout(): Observable<void> {
    const hadSession = this.hint.isSet() || this._user() !== null;
    this.clearSession();
    if (!hadSession) {
      return of(undefined);
    }
    return this.api.post<void>('auth/logout', {}, COOKIE_TRANSPORT).pipe(catchError(() => of(undefined)));
  }

  /**
   * Run once at start-up: continues the previous session if there is one.
   * Never fails; without a usable session the user is simply signed out.
   */
  restoreSession(): Observable<void> {
    if (!this.hint.isSet()) {
      return of(undefined);
    }
    return this.refreshAccessToken().pipe(
      map(() => undefined),
      catchError(() => of(undefined)),
    );
  }

  /**
   * Obtains a new access token. Calls made while one exchange is running share
   * its result, because a refresh token can be used only once.
   */
  refreshAccessToken(): Observable<string> {
    if (this.refreshInFlight) {
      return this.refreshInFlight;
    }
    if (!this.hint.isSet() && this._user() === null) {
      return throwError(() => new ApiException(401, 'TOKEN_INVALID', 'Please sign in again.'));
    }
    this.refreshInFlight = this.exchange().pipe(
      catchError((error: unknown) => {
        // Another tab may have used the token first. If so, the browser now holds the newer
        // cookie, and one more try succeeds. The page cannot look, so it tries once.
        if (toApiException(error).code === 'TOKEN_INVALID' && this.hint.isSet()) {
          return this.exchange();
        }
        return throwError(() => error);
      }),
      tap({
        error: (error: unknown) => {
          // Only a definite rejection ends the session. A network or server failure does not.
          const status = toApiException(error).status;
          if (status === 401 || status === 403) {
            this.clearSession();
          }
        },
      }),
      map((session) => session.accessToken),
      finalize(() => (this.refreshInFlight = null)),
      shareReplay(1),
    );
    return this.refreshInFlight;
  }

  /** After the profile was edited. */
  setUser(user: User): void {
    this._user.set(user);
  }

  clearSession(): void {
    this.accessToken = null;
    this._user.set(null);
    this.hint.clear();
  }

  private exchange(): Observable<AuthSession> {
    return this.api
      .post<AuthSession>('auth/refresh', {}, COOKIE_TRANSPORT)
      .pipe(tap((session) => this.accept(session)));
  }

  private accept(session: AuthSession): User {
    this.accessToken = session.accessToken;
    this.hint.set();
    this._user.set(session.user);
    return session.user;
  }
}

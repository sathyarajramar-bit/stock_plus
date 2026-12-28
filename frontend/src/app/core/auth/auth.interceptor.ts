import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';
import { AuthService } from './auth.service';

const API_PREFIX = '/api/';
/** Sign-in, registration and token exchange are called without an access token. */
const AUTH_PREFIX = '/api/v1/auth/';

/**
 * Sends the access token with API calls. When the server answers 401 because
 * the token has expired, it obtains a new one and repeats the call once, so
 * the rest of the application never sees an expired token. If the session
 * cannot be continued, the user is taken to the sign-in screen.
 */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  if (!request.url.startsWith(API_PREFIX) || request.url.startsWith(AUTH_PREFIX)) {
    return next(request);
  }
  const auth = inject(AuthService);
  const router = inject(Router);
  const tokenUsed = auth.getAccessToken();

  return next(withToken(request, tokenUsed)).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse) || error.status !== 401 || tokenUsed === null) {
        return throwError(() => error);
      }
      return auth.refreshAccessToken().pipe(
        catchError((refreshError: unknown) => {
          if (!auth.isAuthenticated()) {
            void router.navigate(['/login'], { queryParams: { reason: 'session-expired' } });
          }
          return throwError(() => refreshError);
        }),
        switchMap((newToken) => next(withToken(request, newToken))),
      );
    }),
  );
};

function withToken<T>(request: HttpRequest<T>, token: string | null): HttpRequest<T> {
  return token ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : request;
}

import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

/** Screens for signed-in users. Others are sent to sign in and brought back afterwards. */
export const authGuard: CanActivateFn = (_route, state) => {
  if (inject(AuthService).isAuthenticated()) {
    return true;
  }
  const queryParams = state.url === '/' ? {} : { returnUrl: state.url };
  return inject(Router).createUrlTree(['/login'], { queryParams });
};

/** Sign-in and registration make no sense for someone already signed in. */
export const guestGuard: CanActivateFn = () =>
  inject(AuthService).isAuthenticated() ? inject(Router).createUrlTree(['/']) : true;

/** Hides administration screens. The server enforces the same rule on the data. */
export const adminGuard: CanActivateFn = () =>
  inject(AuthService).isAdmin() ? true : inject(Router).createUrlTree(['/']);

/**
 * A return address is taken from the URL, which anyone can craft. Only a path
 * inside this application is accepted, never another site.
 */
export function safeReturnUrl(candidate: string | null | undefined): string {
  if (candidate && candidate.startsWith('/') && !candidate.startsWith('//') && !candidate.includes('\\')) {
    return candidate;
  }
  return '/';
}

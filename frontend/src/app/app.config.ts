import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { ApplicationConfig, inject, provideAppInitializer, provideBrowserGlobalErrorListeners } from '@angular/core';
import { MAT_ICON_DEFAULT_OPTIONS } from '@angular/material/icon';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { routes } from './app.routes';
import { apiErrorInterceptor } from './core/api/api-error.interceptor';
import { authInterceptor } from './core/auth/auth.interceptor';
import { AuthService } from './core/auth/auth.service';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    // Route parameters such as :symbol are passed to the page component as inputs.
    provideRouter(routes, withComponentInputBinding()),
    // Order matters: the first interceptor is the outermost. The auth interceptor must see the raw
    // 401 to refresh the token; whatever still fails is then converted to an ApiException.
    provideHttpClient(withInterceptors([apiErrorInterceptor, authInterceptor])),
    // Continue the previous session before the first route is resolved, so the guards know the user.
    provideAppInitializer(() => inject(AuthService).restoreSession()),
    // Icons come from the self-hosted Material Symbols font (see styles.scss).
    { provide: MAT_ICON_DEFAULT_OPTIONS, useValue: { fontSet: 'material-symbols-outlined' } },
  ],
};

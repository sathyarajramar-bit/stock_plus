import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiClient } from '../../core/api/api-client';
import { User } from '../../core/auth/auth.models';

@Injectable({ providedIn: 'root' })
export class ProfileApi {
  private readonly api = inject(ApiClient);

  updateProfile(fullName: string): Observable<User> {
    return this.api.put<User>('users/me', { fullName });
  }

  /** Ends all of the user's sessions on the server, including the current one. */
  changePassword(currentPassword: string, newPassword: string): Observable<void> {
    return this.api.put<void>('users/me/password', { currentPassword, newPassword });
  }
}

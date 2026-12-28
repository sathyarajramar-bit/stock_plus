import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiClient } from '../../core/api/api-client';
import { Page } from '../../core/api/api.models';
import { User } from '../../core/auth/auth.models';

@Injectable({ providedIn: 'root' })
export class AdminUsersApi {
  private readonly api = inject(ApiClient);

  list(query: string, page: number, size: number): Observable<Page<User>> {
    return this.api.getPage<User>('admin/users', { q: query, page, size });
  }

  setEnabled(userId: number, enabled: boolean): Observable<User> {
    return this.api.put<User>(`admin/users/${userId}/status`, { enabled });
  }
}

import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiClient } from '../../core/api/api-client';
import { Dashboard } from './dashboard.models';

@Injectable({ providedIn: 'root' })
export class DashboardApi {
  private readonly api = inject(ApiClient);

  get(): Observable<Dashboard> {
    return this.api.get<Dashboard>('dashboard');
  }
}

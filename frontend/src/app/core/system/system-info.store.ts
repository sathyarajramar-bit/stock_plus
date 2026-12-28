import { Injectable, computed, inject, signal } from '@angular/core';
import { ApiClient } from '../api/api-client';
import { ApiException } from '../api/api.models';
import { toApiException } from '../api/api-error.interceptor';

export interface SystemInfo {
  name: string;
  version: string;
  schemaVersion: string | null;
  marketDataProvider: string;
  /** True when prices are generated sample data, not real market data. */
  sampleData: boolean;
  marketZone: string;
  serverTime: string;
}

export type LoadStatus = 'loading' | 'ready' | 'error';

/** Application-wide view of the backend's status, loaded once and shared. */
@Injectable({ providedIn: 'root' })
export class SystemInfoStore {
  private readonly api = inject(ApiClient);

  private readonly _status = signal<LoadStatus>('loading');
  private readonly _info = signal<SystemInfo | null>(null);
  private readonly _error = signal<ApiException | null>(null);

  readonly status = this._status.asReadonly();
  readonly info = this._info.asReadonly();
  readonly error = this._error.asReadonly();
  readonly sampleData = computed(() => this._info()?.sampleData === true);

  load(): void {
    this._status.set('loading');
    this._error.set(null);
    this.api.get<SystemInfo>('system/info').subscribe({
      next: (info) => {
        this._info.set(info);
        this._status.set('ready');
      },
      error: (error: unknown) => {
        this._info.set(null);
        this._error.set(toApiException(error));
        this._status.set('error');
      },
    });
  }
}

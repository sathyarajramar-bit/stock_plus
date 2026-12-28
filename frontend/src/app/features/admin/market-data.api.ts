import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiClient } from '../../core/api/api-client';
import { Page } from '../../core/api/api.models';

export type SyncStatus = 'RUNNING' | 'SUCCESS' | 'PARTIAL' | 'FAILED';

export interface SyncRun {
  id: number;
  provider: string;
  dataType: string;
  trigger: 'MANUAL' | 'STARTUP' | 'SCHEDULED';
  triggeredBy: string;
  /** Absent when the run continued each stock's stored history. */
  fromDate: string | null;
  toDate: string;
  status: SyncStatus;
  stocksTotal: number;
  stocksSucceeded: number;
  stocksFailed: number;
  rowsInserted: number;
  rowsUpdated: number;
  /** Candles the provider sent that failed validation and were not stored. */
  rowsRejected: number;
  /** Trading days in the synced range that still have no candle. */
  rowsMissing: number;
  errorMessage: string | null;
  startedAt: string;
  finishedAt: string | null;
}

export interface ProviderInfo {
  id: string;
  sampleData: boolean;
  intraday: boolean;
  liveQuotes: boolean;
}

@Injectable({ providedIn: 'root' })
export class MarketDataApi {
  private readonly api = inject(ApiClient);

  provider(): Observable<ProviderInfo> {
    return this.api.get<ProviderInfo>('admin/market-data/provider');
  }

  /** Starts a sync that continues every stock's stored history up to the last completed trading day. */
  startSync(): Observable<SyncRun> {
    return this.api.post<SyncRun>('admin/market-data/sync', {});
  }

  runs(page: number, size: number): Observable<Page<SyncRun>> {
    return this.api.getPage<SyncRun>('admin/market-data/sync-runs', { page, size });
  }
}

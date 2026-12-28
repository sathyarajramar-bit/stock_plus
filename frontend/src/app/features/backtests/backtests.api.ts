import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiClient } from '../../core/api/api-client';
import { Page } from '../../core/api/api.models';
import { Backtest, BacktestDefaults, BacktestRequest, BacktestSummary, BacktestTrade } from './backtests.models';

@Injectable({ providedIn: 'root' })
export class BacktestsApi {
  private readonly api = inject(ApiClient);

  defaults(): Observable<BacktestDefaults> {
    return this.api.get<BacktestDefaults>('backtests/defaults');
  }

  /** Runs a backtest; the server keeps the result. */
  run(request: BacktestRequest): Observable<Backtest> {
    return this.api.post<Backtest>('backtests', request);
  }

  /** The user's results, newest first. */
  list(page: number, size: number): Observable<Page<BacktestSummary>> {
    return this.api.getPage<BacktestSummary>('backtests', { page, size });
  }

  get(id: number): Observable<Backtest> {
    return this.api.get<Backtest>(`backtests/${id}`);
  }

  /** In the order the trades were closed. */
  trades(id: number, page: number, size: number): Observable<Page<BacktestTrade>> {
    return this.api.getPage<BacktestTrade>(`backtests/${id}/trades`, { page, size });
  }

  delete(id: number): Observable<void> {
    return this.api.delete(`backtests/${id}`);
  }
}

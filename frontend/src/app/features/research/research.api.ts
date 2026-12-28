import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiClient } from '../../core/api/api-client';
import { Page } from '../../core/api/api.models';
import { AnalysisDay, AnalysisRun, ResearchWatchlist, StockAnalysis, Strategy } from './research.models';

@Injectable({ providedIn: 'root' })
export class ResearchApi {
  private readonly api = inject(ApiClient);

  /** The strategies the daily analysis works through. */
  strategies(): Observable<Strategy[]> {
    return this.api.get<Strategy[]>('strategies');
  }

  /**
   * The research watchlist of a strategy.
   *
   * @param asOf the latest analysed day up to this day (yyyy-MM-dd); an empty string for the latest of all
   */
  watchlist(strategyId: number, asOf: string): Observable<ResearchWatchlist> {
    return this.api.get<ResearchWatchlist>('research-watchlist', { strategyId, asOf });
  }

  /** The days a strategy was analysed, newest first. */
  days(strategyId: number, page: number, size: number): Observable<Page<AnalysisDay>> {
    return this.api.getPage<AnalysisDay>('research-watchlist/days', { strategyId, page, size });
  }

  /** What the analysis stored about a stock, newest day first. */
  ofStock(symbol: string, page: number, size: number): Observable<Page<StockAnalysis>> {
    return this.api.getPage<StockAnalysis>(`stocks/${encodeURIComponent(symbol)}/analysis`, { page, size });
  }

  // --- administrators ---

  allStrategies(): Observable<Strategy[]> {
    return this.api.get<Strategy[]>('admin/strategies');
  }

  /** Switches a strategy on or off, keeping everything else about it. */
  setActive(strategy: Strategy, active: boolean): Observable<Strategy> {
    return this.api.put<Strategy>(`admin/strategies/${strategy.id}`, {
      name: strategy.name,
      description: strategy.description ?? null,
      definition: strategy.definition ?? null,
      minScore: strategy.minScore ?? null,
      maxStocks: strategy.maxStocks,
      active,
    });
  }

  /** Runs the analysis and waits for it. */
  runAnalysis(): Observable<AnalysisRun> {
    return this.api.post<AnalysisRun>('admin/analysis/run', null);
  }

  runs(page: number, size: number): Observable<Page<AnalysisRun>> {
    return this.api.getPage<AnalysisRun>('admin/analysis/runs', { page, size });
  }
}

import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiClient } from '../../core/api/api-client';
import { Page } from '../../core/api/api.models';
import { IndicatorSeries, LatestIndicators, PriceHistory, StockDetail, StockSummary } from './stocks.models';

@Injectable({ providedIn: 'root' })
export class StocksApi {
  private readonly api = inject(ApiClient);

  list(query: string, sector: string, page: number, size: number): Observable<Page<StockSummary>> {
    return this.api.getPage<StockSummary>('stocks', { q: query, sector, page, size });
  }

  sectors(): Observable<string[]> {
    return this.api.get<string[]>('stocks/sectors');
  }

  detail(symbol: string): Observable<StockDetail> {
    return this.api.get<StockDetail>(`stocks/${symbolPath(symbol)}`);
  }

  /** Daily candles of a date range (yyyy-MM-dd, both ends included). */
  prices(symbol: string, from: string, to: string): Observable<PriceHistory> {
    return this.api.get<PriceHistory>(`stocks/${symbolPath(symbol)}/prices`, { from, to });
  }

  /** Stored daily indicators of a date range (yyyy-MM-dd, both ends included). */
  indicators(symbol: string, from: string, to: string): Observable<IndicatorSeries> {
    return this.api.get<IndicatorSeries>(`stocks/${symbolPath(symbol)}/indicators`, { from, to });
  }

  /** Indicators of the stock's most recent trading day. */
  latestIndicators(symbol: string): Observable<LatestIndicators> {
    return this.api.get<LatestIndicators>(`stocks/${symbolPath(symbol)}/indicators/latest`);
  }
}

/** Symbols such as "M&M" contain characters that have a meaning in a URL. */
function symbolPath(symbol: string): string {
  return encodeURIComponent(symbol);
}

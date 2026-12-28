import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiClient } from '../../core/api/api-client';
import { Paged } from '../../core/api/api.models';
import { PatternCatalogue, PatternScan, StockPatterns } from './patterns.models';

@Injectable({ providedIn: 'root' })
export class PatternsApi {
  private readonly api = inject(ApiClient);

  /** Patterns of one stock that completed in a date range (yyyy-MM-dd, both ends included). */
  forStock(symbol: string, from: string, to: string): Observable<StockPatterns> {
    return this.api.get<StockPatterns>(`stocks/${encodeURIComponent(symbol)}/patterns`, { from, to });
  }

  /**
   * Patterns across all stocks, newest first.
   *
   * @param pattern a pattern code, or an empty string for all patterns
   */
  scan(pattern: string, from: string, to: string, page: number, size: number): Observable<Paged<PatternScan>> {
    return this.api.getPaged<PatternScan>('patterns', { pattern, from, to, page, size });
  }

  catalogue(): Observable<PatternCatalogue> {
    return this.api.get<PatternCatalogue>('patterns/catalogue');
  }
}

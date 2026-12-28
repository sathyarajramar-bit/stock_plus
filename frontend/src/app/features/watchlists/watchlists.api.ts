import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiClient } from '../../core/api/api-client';
import { Watchlist, WatchlistDraft, WatchlistSummary } from './watchlists.models';

@Injectable({ providedIn: 'root' })
export class WatchlistsApi {
  private readonly api = inject(ApiClient);

  /** The user's watchlists; with a symbol, each also says whether it holds that stock. */
  list(symbol?: string): Observable<WatchlistSummary[]> {
    return this.api.get<WatchlistSummary[]>('watchlists', symbol ? { symbol } : undefined);
  }

  get(id: number): Observable<Watchlist> {
    return this.api.get<Watchlist>(`watchlists/${id}`);
  }

  create(draft: WatchlistDraft): Observable<Watchlist> {
    return this.api.post<Watchlist>('watchlists', draft);
  }

  update(id: number, draft: WatchlistDraft): Observable<Watchlist> {
    return this.api.put<Watchlist>(`watchlists/${id}`, draft);
  }

  delete(id: number): Observable<void> {
    return this.api.delete(`watchlists/${id}`);
  }

  addStock(id: number, symbol: string, note = ''): Observable<Watchlist> {
    return this.api.post<Watchlist>(`watchlists/${id}/stocks`, { symbol, note });
  }

  updateNote(id: number, symbol: string, note: string): Observable<Watchlist> {
    return this.api.put<Watchlist>(`watchlists/${id}/stocks/${encodeURIComponent(symbol)}`, { note });
  }

  removeStock(id: number, symbol: string): Observable<Watchlist> {
    return this.api.delete<Watchlist>(`watchlists/${id}/stocks/${encodeURIComponent(symbol)}`);
  }
}

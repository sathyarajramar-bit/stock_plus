import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { WatchlistsApi } from './watchlists.api';

const ok = (data: unknown) => ({ success: true, data, timestamp: 't' });

describe('WatchlistsApi', () => {
  let api: WatchlistsApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(WatchlistsApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists the watchlists, optionally asking about one stock', () => {
    api.list().subscribe();
    http.expectOne('/api/v1/watchlists').flush(ok([]));

    api.list('M&M').subscribe();
    const request = http.expectOne((r) => r.url === '/api/v1/watchlists');
    expect(request.request.params.get('symbol')).toBe('M&M');
    request.flush(ok([]));
  });

  it('creates, renames and deletes a watchlist', () => {
    api.create({ name: 'Banks', description: '' }).subscribe();
    const created = http.expectOne('/api/v1/watchlists');
    expect(created.request.method).toBe('POST');
    expect(created.request.body).toEqual({ name: 'Banks', description: '' });
    created.flush(ok({}));

    api.update(7, { name: 'Private banks', description: 'd' }).subscribe();
    const updated = http.expectOne('/api/v1/watchlists/7');
    expect(updated.request.method).toBe('PUT');
    updated.flush(ok({}));

    let done = false;
    api.delete(7).subscribe(() => (done = true));
    const deleted = http.expectOne('/api/v1/watchlists/7');
    expect(deleted.request.method).toBe('DELETE');
    deleted.flush(ok(null));
    expect(done).toBe(true);
  });

  it('adds a stock, changes its note and removes it, escaping the symbol in the path', () => {
    api.addStock(7, 'M&M', 'note').subscribe();
    const added = http.expectOne('/api/v1/watchlists/7/stocks');
    expect(added.request.body).toEqual({ symbol: 'M&M', note: 'note' });
    added.flush(ok({}));

    api.updateNote(7, 'M&M', 'new').subscribe();
    const noted = http.expectOne('/api/v1/watchlists/7/stocks/M%26M');
    expect(noted.request.method).toBe('PUT');
    expect(noted.request.body).toEqual({ note: 'new' });
    noted.flush(ok({}));

    api.removeStock(7, 'M&M').subscribe();
    const removed = http.expectOne('/api/v1/watchlists/7/stocks/M%26M');
    expect(removed.request.method).toBe('DELETE');
    removed.flush(ok({ stocks: [] }));
  });
});

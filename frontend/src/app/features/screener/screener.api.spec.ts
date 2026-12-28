import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { ScreenerApi } from './screener.api';
import { ScreenNode } from './screener.models';

const DEFINITION: ScreenNode = {
  type: 'GROUP',
  match: 'ALL',
  children: [{ type: 'COMPARE', field: 'RSI_14', operator: 'LESS_THAN', value: 30 }],
};

describe('ScreenerApi', () => {
  let api: ScreenerApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(ScreenerApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('posts the screen with the page in the query and returns the page details with the result', async () => {
    const result = firstValueFrom(api.run({ definition: DEFINITION, sortBy: 'RSI_14', descending: true }, 1, 10));

    const request = http.expectOne((r) => r.url === '/api/v1/screens/run');
    expect(request.request.method).toBe('POST');
    expect(request.request.params.get('page')).toBe('1');
    expect(request.request.params.get('size')).toBe('10');
    expect(request.request.body).toEqual({ definition: DEFINITION, sortBy: 'RSI_14', descending: true });
    request.flush({
      success: true,
      data: { tradeDate: '2026-06-12', stocksMatched: 12, matches: [{ symbol: 'INFY' }] },
      meta: { page: 1, size: 10, totalElements: 12, totalPages: 2 },
      timestamp: 't',
    });

    const paged = await result;
    expect(paged.data.matches).toHaveLength(1);
    expect(paged.meta.totalElements).toBe(12);
  });

  it('treats a result without page details as an unexpected response', async () => {
    const result = firstValueFrom(api.run({ definition: DEFINITION }, 0, 25));

    http.expectOne((r) => r.url === '/api/v1/screens/run').flush({ success: true, data: { matches: [] }, timestamp: 't' });

    await expect(result).rejects.toMatchObject({ code: 'UNEXPECTED_RESPONSE' });
  });

  it('loads the catalogue and the saved screens', () => {
    api.catalogue().subscribe();
    api.saved().subscribe();

    http.expectOne('/api/v1/screens/catalogue').flush({ success: true, data: { fields: [] }, timestamp: 't' });
    const saved = http.expectOne('/api/v1/screens');
    expect(saved.request.method).toBe('GET');
    saved.flush({ success: true, data: [], timestamp: 't' });
  });

  it('creates, replaces and deletes a saved screen', () => {
    const body = { name: 'Low RSI', definition: DEFINITION };
    api.create(body).subscribe();
    api.update(7, body).subscribe();
    api.remove(7).subscribe();

    const created = http.expectOne((r) => r.url === '/api/v1/screens' && r.method === 'POST');
    expect(created.request.body).toEqual(body);
    created.flush({ success: true, data: { id: 7 }, timestamp: 't' });
    const updated = http.expectOne((r) => r.url === '/api/v1/screens/7' && r.method === 'PUT');
    expect(updated.request.body).toEqual(body);
    updated.flush({ success: true, data: { id: 7 }, timestamp: 't' });
    http.expectOne((r) => r.url === '/api/v1/screens/7' && r.method === 'DELETE').flush({ success: true, timestamp: 't' });
  });
});

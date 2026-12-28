import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { StocksApi } from './stocks.api';

describe('StocksApi', () => {
  let api: StocksApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(StocksApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists a page of stocks, leaving out filters that are not set', async () => {
    const result = firstValueFrom(api.list('', 'Banking', 1, 20));

    const request = http.expectOne((r) => r.url === '/api/v1/stocks');
    expect(request.request.params.keys().sort()).toEqual(['page', 'sector', 'size']);
    expect(request.request.params.get('sector')).toBe('Banking');
    request.flush({
      success: true,
      data: [{ id: 1, symbol: 'SBIN' }],
      meta: { page: 1, size: 20, totalElements: 21, totalPages: 2 },
      timestamp: 't',
    });

    const page = await result;
    expect(page.items).toHaveLength(1);
    expect(page.meta.totalElements).toBe(21);
  });

  it('encodes symbols that contain URL characters', () => {
    api.detail('M&M').subscribe();
    http.expectOne('/api/v1/stocks/M%26M').flush({ success: true, data: {}, timestamp: 't' });

    api.detail('BAJAJ-AUTO').subscribe();
    http.expectOne('/api/v1/stocks/BAJAJ-AUTO').flush({ success: true, data: {}, timestamp: 't' });
  });

  it('requests the candles of a date range', () => {
    api.prices('M&M', '2026-01-01', '2026-06-12').subscribe();

    const request = http.expectOne((r) => r.url === '/api/v1/stocks/M%26M/prices');
    expect(request.request.params.get('from')).toBe('2026-01-01');
    expect(request.request.params.get('to')).toBe('2026-06-12');
    request.flush({ success: true, data: { candles: [] }, timestamp: 't' });
  });
});

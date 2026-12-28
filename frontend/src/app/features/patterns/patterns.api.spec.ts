import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { PatternsApi } from './patterns.api';

describe('PatternsApi', () => {
  let api: PatternsApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(PatternsApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('requests the patterns of a stock for a date range, encoding the symbol', () => {
    api.forStock('M&M', '2026-01-01', '2026-06-12').subscribe();

    const request = http.expectOne((r) => r.url === '/api/v1/stocks/M%26M/patterns');
    expect(request.request.params.get('from')).toBe('2026-01-01');
    expect(request.request.params.get('to')).toBe('2026-06-12');
    request.flush({ success: true, data: { patterns: [] }, timestamp: 't' });
  });

  it('scans all patterns when none is chosen and returns the page details with the payload', async () => {
    const result = firstValueFrom(api.scan('', '2026-06-06', '2026-06-12', 2, 25));

    const request = http.expectOne((r) => r.url === '/api/v1/patterns');
    expect(request.request.params.keys().sort()).toEqual(['from', 'page', 'size', 'to']);
    expect(request.request.params.get('page')).toBe('2');
    request.flush({
      success: true,
      data: { from: '2026-06-06', to: '2026-06-12', detections: [{ symbol: 'INFY' }] },
      meta: { page: 2, size: 25, totalElements: 51, totalPages: 3 },
      timestamp: 't',
    });

    const paged = await result;
    expect(paged.data.detections).toHaveLength(1);
    expect(paged.meta.totalElements).toBe(51);
  });

  it('limits the scan to one pattern when asked', () => {
    api.scan('HAMMER', '2026-06-06', '2026-06-12', 0, 25).subscribe();

    const request = http.expectOne((r) => r.url === '/api/v1/patterns');
    expect(request.request.params.get('pattern')).toBe('HAMMER');
    request.flush({
      success: true,
      data: { detections: [] },
      meta: { page: 0, size: 25, totalElements: 0, totalPages: 0 },
      timestamp: 't',
    });
  });

  it('treats a scan answer without page details as an unexpected response', async () => {
    const result = firstValueFrom(api.scan('', '2026-06-06', '2026-06-12', 0, 25));

    http.expectOne((r) => r.url === '/api/v1/patterns').flush({ success: true, data: { detections: [] }, timestamp: 't' });

    await expect(result).rejects.toMatchObject({ code: 'UNEXPECTED_RESPONSE' });
  });

  it('loads the catalogue of definitions', () => {
    api.catalogue().subscribe();
    http.expectOne('/api/v1/patterns/catalogue').flush({ success: true, data: { patterns: [] }, timestamp: 't' });
  });
});

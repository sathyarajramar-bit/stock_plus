import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { ScoresApi } from './scores.api';

describe('ScoresApi', () => {
  let api: ScoresApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(ScoresApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('asks for a page of the ranking without a classification when all are wanted', async () => {
    const result = firstValueFrom(api.ranking('', 1, 25));

    const request = http.expectOne((r) => r.url === '/api/v1/scores');
    expect(request.request.params.keys().sort()).toEqual(['page', 'size']);
    request.flush({
      success: true,
      data: { tradeDate: '2026-06-12', scores: [{ symbol: 'INFY' }] },
      meta: { page: 1, size: 25, totalElements: 33, totalPages: 2 },
      timestamp: 't',
    });

    const paged = await result;
    expect(paged.data.scores).toHaveLength(1);
    expect(paged.meta.totalElements).toBe(33);
  });

  it('limits the ranking to one classification when asked', () => {
    api.ranking('STRONG_CANDIDATE', 0, 10).subscribe();

    const request = http.expectOne((r) => r.url === '/api/v1/scores');
    expect(request.request.params.get('classification')).toBe('STRONG_CANDIDATE');
    request.flush({
      success: true,
      data: { scores: [] },
      meta: { page: 0, size: 10, totalElements: 0, totalPages: 0 },
      timestamp: 't',
    });
  });

  it('requests the latest score of a stock, encoding the symbol', () => {
    api.latest('M&M').subscribe();
    http.expectOne('/api/v1/stocks/M%26M/score').flush({ success: true, data: { components: [] }, timestamp: 't' });
  });

  it('loads the methodology', () => {
    api.methodology().subscribe();
    http.expectOne('/api/v1/scores/methodology').flush({ success: true, data: {}, timestamp: 't' });
  });

  it('sends a changed profile to the administration endpoint', () => {
    const body = {
      weights: { RSI: 10, MACD: 0, EMA_TREND: 0, VOLUME: 0, PATTERN: 0, BREAKOUT: 0, RISK_REWARD: 0 },
      strongMin: 90,
      potentialMin: 50,
      neutralMin: 30,
    };
    api.updateProfile(body).subscribe();

    const request = http.expectOne('/api/v1/admin/scoring/profile');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual(body);
    request.flush({ success: true, data: {}, timestamp: 't' });
  });
});

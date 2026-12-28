import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { ResearchApi } from './research.api';
import { StockAnalysis, Strategy, outcomeOf, selectionRule } from './research.models';

const STRATEGY: Strategy = {
  id: 7,
  name: 'Trend with momentum',
  description: 'An uptrend.',
  conditions: 'All of: Close is above EMA (20); EMA (20) is above EMA (50)',
  definition: { type: 'GROUP', match: 'ALL', children: [] },
  minScore: 55,
  maxStocks: 20,
  active: true,
  systemDefined: true,
  updatedAt: 't',
};

const ANALYSIS: StockAnalysis = {
  tradeDate: '2026-06-12',
  strategyId: 7,
  strategyName: 'Trend with momentum',
  selected: false,
  rank: null,
  conditionsMet: true,
  missingData: false,
  scoreMet: true,
  score: 61,
  classification: 'POTENTIAL_CANDIDATE',
  close: 100,
  reasons: [],
};

describe('research models', () => {
  it('states how a strategy picks its stocks', () => {
    expect(selectionRule(STRATEGY)).toBe(
      'Conditions: All of: Close is above EMA (20); EMA (20) is above EMA (50). Research score of at least 55. ' +
        'At most 20 stocks, highest score first.',
    );
    expect(selectionRule({ ...STRATEGY, conditions: null, definition: null, minScore: 60 })).toBe(
      'Research score of at least 60. At most 20 stocks, highest score first.',
    );
    expect(selectionRule({ ...STRATEGY, minScore: null, maxStocks: 5 })).toContain('At most 5 stocks');
  });

  it('says why a stock is or is not on a list', () => {
    expect(outcomeOf({ ...ANALYSIS, selected: true, rank: 3 })).toBe('On the list, position 3');
    expect(outcomeOf({ ...ANALYSIS, conditionsMet: false })).toBe('Not listed: conditions not met');
    expect(outcomeOf({ ...ANALYSIS, conditionsMet: false, missingData: true })).toBe(
      'Not listed: data missing for a condition',
    );
    expect(outcomeOf({ ...ANALYSIS, scoreMet: false })).toBe('Not listed: score too low');
    expect(outcomeOf(ANALYSIS)).toBe('Not listed: the list was full');
  });
});

describe('ResearchApi', () => {
  let api: ResearchApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(ResearchApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('asks for the latest watchlist of a strategy when no day is given', () => {
    api.watchlist(7, '').subscribe();

    const request = http.expectOne((r) => r.url === '/api/v1/research-watchlist');
    expect(request.request.params.keys()).toEqual(['strategyId']);
    expect(request.request.params.get('strategyId')).toBe('7');
    request.flush({ success: true, data: { entries: [] }, timestamp: 't' });
  });

  it('asks for the watchlist of a past day', () => {
    api.watchlist(7, '2026-06-05').subscribe();

    const request = http.expectOne((r) => r.url === '/api/v1/research-watchlist');
    expect(request.request.params.get('asOf')).toBe('2026-06-05');
    request.flush({ success: true, data: { entries: [] }, timestamp: 't' });
  });

  it('pages through the analysed days and the history of a stock', async () => {
    const days = firstValueFrom(api.days(7, 1, 10));
    const daysRequest = http.expectOne((r) => r.url === '/api/v1/research-watchlist/days');
    expect(daysRequest.request.params.get('page')).toBe('1');
    daysRequest.flush({
      success: true,
      data: [{ tradeDate: '2026-06-12' }],
      meta: { page: 1, size: 10, totalElements: 11, totalPages: 2 },
      timestamp: 't',
    });
    expect((await days).meta.totalElements).toBe(11);

    api.ofStock('M&M', 0, 8).subscribe();
    http
      .expectOne((r) => r.url === '/api/v1/stocks/M%26M/analysis')
      .flush({ success: true, data: [], meta: { page: 0, size: 8, totalElements: 0, totalPages: 0 }, timestamp: 't' });
  });

  it('switches a strategy off by sending it back whole', () => {
    api.setActive(STRATEGY, false).subscribe();

    const request = http.expectOne('/api/v1/admin/strategies/7');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({
      name: 'Trend with momentum',
      description: 'An uptrend.',
      definition: STRATEGY.definition,
      minScore: 55,
      maxStocks: 20,
      active: false,
    });
    request.flush({ success: true, data: STRATEGY, timestamp: 't' });
  });

  it('runs the analysis and lists the runs', () => {
    api.runAnalysis().subscribe();
    const run = http.expectOne('/api/v1/admin/analysis/run');
    expect(run.request.method).toBe('POST');
    run.flush({ success: true, data: {}, timestamp: 't' });

    api.runs(0, 10).subscribe();
    http
      .expectOne((r) => r.url === '/api/v1/admin/analysis/runs')
      .flush({ success: true, data: [], meta: { page: 0, size: 10, totalElements: 0, totalPages: 0 }, timestamp: 't' });
    api.strategies().subscribe();
    http.expectOne('/api/v1/strategies').flush({ success: true, data: [], timestamp: 't' });
    api.allStrategies().subscribe();
    http.expectOne('/api/v1/admin/strategies').flush({ success: true, data: [], timestamp: 't' });
  });
});

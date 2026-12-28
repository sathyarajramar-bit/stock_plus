import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { describe, expect, it } from 'vitest';
import { BacktestsApi } from './backtests.api';
import {
  Backtest,
  BacktestDefaults,
  draftFrom,
  draftOf,
  draftProblems,
  exitRule,
  parseSymbols,
  toRequest,
} from './backtests.models';

const TODAY = '2026-06-12';
const defaults: BacktestDefaults = {
  parameters: {
    initialCapital: 1000000,
    maxPositions: 5,
    stopLossPercent: 5,
    targetPercent: 10,
    maxHoldingDays: 20,
    brokeragePercent: 0.03,
    taxesPercent: 0.1,
    slippagePercent: 0.05,
  },
  maxYears: 5,
  maxSymbols: 50,
  maxStoredResults: 50,
  earliestDate: '2024-01-01',
  latestDate: '2026-06-12',
  rules: [],
};

describe('backtest form', () => {
  it('starts with the server values and the last year of stored prices', () => {
    const draft = draftOf(defaults, 3);

    expect(draft).toMatchObject({ strategyId: 3, from: '2025-06-12', to: '2026-06-12', initialCapital: '1000000' });
    expect(draft.stopLossPercent).toBe('5');
    expect(draftProblems(draft, defaults, TODAY)).toEqual({});
  });

  it('starts at the first stored day when there is less than a year of prices', () => {
    expect(draftOf({ ...defaults, earliestDate: '2026-02-01' }, 1).from).toBe('2026-02-01');
    expect(draftOf({ ...defaults, earliestDate: null, latestDate: null }, 1)).toMatchObject({ from: '', to: '' });
  });

  it('turns a valid form into a request', () => {
    const request = toRequest({ ...draftOf(defaults, 3), symbols: 'tcs, infy  TCS', stopLossPercent: ' ' });

    expect(request).toEqual({
      strategyId: 3,
      from: '2025-06-12',
      to: '2026-06-12',
      symbols: ['TCS', 'INFY'],
      parameters: { ...defaults.parameters, stopLossPercent: null },
    });
  });

  it('checks the period', () => {
    const draft = draftOf(defaults, 3);
    expect(draftProblems({ ...draft, from: '2026-06-12' }, defaults, TODAY).to).toContain('after it starts');
    expect(draftProblems({ ...draft, to: '2026-06-13' }, defaults, TODAY).to).toContain('future');
    expect(draftProblems({ ...draft, from: '2021-06-11' }, defaults, TODAY).to).toContain('at most 5 years');
    expect(draftProblems({ ...draft, from: '2021-06-12' }, defaults, TODAY).to).toBeUndefined();
    expect(draftProblems({ ...draft, from: '' }, defaults, TODAY).from).toBeTruthy();
    expect(draftProblems({ ...draft, strategyId: null }, defaults, TODAY).strategyId).toBeTruthy();
  });

  it('checks the figures, leaving stop and target optional', () => {
    const draft = draftOf(defaults, 3);
    expect(draftProblems({ ...draft, stopLossPercent: '', targetPercent: '' }, defaults, TODAY)).toEqual({});
    expect(draftProblems({ ...draft, initialCapital: '500' }, defaults, TODAY).initialCapital).toBeTruthy();
    expect(draftProblems({ ...draft, maxPositions: '2.5' }, defaults, TODAY).maxPositions).toContain('whole');
    expect(draftProblems({ ...draft, maxHoldingDays: '' }, defaults, TODAY).maxHoldingDays).toBeTruthy();
    expect(draftProblems({ ...draft, stopLossPercent: '95' }, defaults, TODAY).stopLossPercent).toBeTruthy();
    expect(draftProblems({ ...draft, brokeragePercent: '-1' }, defaults, TODAY).brokeragePercent).toBeTruthy();
    expect(draftProblems({ ...draft, slippagePercent: '0' }, defaults, TODAY).slippagePercent).toBeUndefined();
  });

  it('limits how many stocks can be named', () => {
    const many = Array.from({ length: 51 }, (_, i) => `S${i}`).join(',');
    expect(draftProblems({ ...draftOf(defaults, 3), symbols: many }, defaults, TODAY).symbols).toContain('at most 50');
    expect(parseSymbols(' tcs;INFY,\n m&m ')).toEqual(['TCS', 'INFY', 'M&M']);
    expect(parseSymbols('')).toEqual([]);
  });

  it('refills the form from an earlier run', () => {
    const backtest = {
      strategyId: 4,
      from: '2025-01-01',
      to: '2025-12-31',
      symbols: ['INFY', 'TCS'],
      parameters: { ...defaults.parameters, stopLossPercent: null },
    } as Backtest;

    expect(draftFrom(backtest)).toMatchObject({ strategyId: 4, symbols: 'INFY, TCS', stopLossPercent: '', targetPercent: '10' });
  });

  it('says in words how positions are left', () => {
    expect(exitRule(defaults.parameters)).toBe('5% stop · 10% target · 20 days at most');
    expect(exitRule({ ...defaults.parameters, stopLossPercent: null, targetPercent: null, maxHoldingDays: 1 })).toBe(
      '1 day at most',
    );
  });
});

describe('BacktestsApi', () => {
  it('runs, lists, reads and deletes backtests', () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const api = TestBed.inject(BacktestsApi);
    const http = TestBed.inject(HttpTestingController);
    const ok = (data: unknown, meta?: unknown) => ({ success: true, data, meta, timestamp: 't' });

    api.defaults().subscribe();
    http.expectOne('/api/v1/backtests/defaults').flush(ok(defaults));

    api.run(toRequest(draftOf(defaults, 3))).subscribe();
    const run = http.expectOne('/api/v1/backtests');
    expect(run.request.method).toBe('POST');
    expect(run.request.body.parameters.maxPositions).toBe(5);
    run.flush(ok({}));

    api.list(0, 10).subscribe();
    http.expectOne((r) => r.url === '/api/v1/backtests' && r.method === 'GET').flush(ok([], { page: 0, size: 10, totalElements: 0, totalPages: 0 }));
    api.get(8).subscribe();
    http.expectOne('/api/v1/backtests/8').flush(ok({}));
    api.trades(8, 2, 25).subscribe();
    const trades = http.expectOne((r) => r.url === '/api/v1/backtests/8/trades');
    expect(trades.request.params.get('page')).toBe('2');
    trades.flush(ok([], { page: 2, size: 25, totalElements: 0, totalPages: 0 }));
    api.delete(8).subscribe();
    expect(http.expectOne('/api/v1/backtests/8').request.method).toBe('DELETE');
    http.verify();
  });
});

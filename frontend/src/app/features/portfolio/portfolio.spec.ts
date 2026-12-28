import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { describe, expect, it } from 'vitest';
import { PortfolioApi } from './portfolio.api';
import { TradeDraft, draftAmount, emptyDraft, toRequest, tradeProblems } from './portfolio.models';

const TODAY = '2026-06-12';
const valid: TradeDraft = {
  type: 'BUY',
  symbol: ' reliance ',
  tradeDate: '2026-06-10',
  quantity: '10',
  price: '2450.5',
  charges: '',
  note: ' first lot ',
};

describe('trade form', () => {
  it('starts as a purchase dated today', () => {
    expect(emptyDraft(TODAY)).toMatchObject({ type: 'BUY', tradeDate: TODAY, symbol: '', quantity: '' });
  });

  it('accepts a complete trade and turns it into a request', () => {
    expect(tradeProblems(valid, TODAY)).toEqual({});
    expect(toRequest(valid)).toEqual({
      symbol: 'RELIANCE',
      type: 'BUY',
      tradeDate: '2026-06-10',
      quantity: 10,
      price: 2450.5,
      charges: 0,
      note: 'first lot',
    });
    expect(toRequest({ ...valid, type: 'SELL', charges: '12.50' })).toMatchObject({ type: 'SELL', charges: 12.5 });
  });

  it('names every missing field of an empty form', () => {
    const problems = tradeProblems({ ...emptyDraft(TODAY), tradeDate: '' }, TODAY);
    expect(Object.keys(problems).sort()).toEqual(['price', 'quantity', 'symbol', 'tradeDate']);
  });

  it('refuses a future day but accepts today', () => {
    expect(tradeProblems({ ...valid, tradeDate: '2026-06-13' }, TODAY).tradeDate).toContain('future');
    expect(tradeProblems({ ...valid, tradeDate: TODAY }, TODAY).tradeDate).toBeUndefined();
  });

  it('wants whole shares and a positive price with at most four decimals', () => {
    for (const quantity of ['0', '1.5', '-3', 'ten', '100000001']) {
      expect(tradeProblems({ ...valid, quantity }, TODAY).quantity, quantity).toBeTruthy();
    }
    for (const price of ['0', '-1', '1.23456', 'abc', '1,000']) {
      expect(tradeProblems({ ...valid, price }, TODAY).price, price).toBeTruthy();
    }
    expect(tradeProblems({ ...valid, price: '0.0001' }, TODAY).price).toBeUndefined();
  });

  it('wants charges, when given, as an amount with at most two decimals', () => {
    expect(tradeProblems({ ...valid, charges: '20' }, TODAY).charges).toBeUndefined();
    expect(tradeProblems({ ...valid, charges: '0' }, TODAY).charges).toBeUndefined();
    for (const charges of ['-1', '1.234', 'x']) {
      expect(tradeProblems({ ...valid, charges }, TODAY).charges, charges).toBeTruthy();
    }
  });

  it('shows the amount once quantity and price are numbers', () => {
    expect(draftAmount(valid)).toBe(24505);
    expect(draftAmount({ ...valid, quantity: '3', price: '33.335' })).toBe(100.01);
    expect(draftAmount({ ...valid, price: '' })).toBeNull();
    expect(draftAmount({ ...valid, quantity: 'x' })).toBeNull();
  });
});

describe('PortfolioApi', () => {
  it('reads, records and removes trades', () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const api = TestBed.inject(PortfolioApi);
    const http = TestBed.inject(HttpTestingController);
    const ok = (data: unknown, meta?: unknown) => ({ success: true, data, meta, timestamp: 't' });

    api.list().subscribe();
    http.expectOne('/api/v1/portfolios').flush(ok([]));
    api.get(3).subscribe();
    http.expectOne('/api/v1/portfolios/3').flush(ok({}));

    let total = -1;
    api.transactions(3, 1, 25).subscribe((page) => (total = page.meta.totalElements));
    const listed = http.expectOne((r) => r.url === '/api/v1/portfolios/3/transactions');
    expect(listed.request.params.get('page')).toBe('1');
    expect(listed.request.params.get('size')).toBe('25');
    listed.flush(ok([], { page: 1, size: 25, totalElements: 30, totalPages: 2 }));
    expect(total).toBe(30);

    api.addTransaction(3, toRequest(valid)).subscribe();
    const added = http.expectOne('/api/v1/portfolios/3/transactions');
    expect(added.request.method).toBe('POST');
    expect(added.request.body.symbol).toBe('RELIANCE');
    added.flush(ok({}));

    api.deleteTransaction(3, 9).subscribe();
    const removed = http.expectOne('/api/v1/portfolios/3/transactions/9');
    expect(removed.request.method).toBe('DELETE');
    removed.flush(ok(null));
    http.verify();
  });
});

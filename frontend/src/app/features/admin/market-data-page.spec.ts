import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { SyncRun } from './market-data.api';
import { MarketDataPage, POLL_INTERVAL_MS } from './market-data-page';

const RUNS_URL = '/api/v1/admin/market-data/sync-runs';

function run(status: SyncRun['status'], overrides: Partial<SyncRun> = {}): SyncRun {
  return {
    id: 7,
    provider: 'mock',
    dataType: 'DAILY_PRICES',
    trigger: 'MANUAL',
    triggeredBy: 'user:1',
    fromDate: null,
    toDate: '2026-06-12',
    status,
    stocksTotal: 33,
    stocksSucceeded: status === 'RUNNING' ? 0 : 33,
    stocksFailed: 0,
    rowsInserted: status === 'RUNNING' ? 0 : 120,
    rowsUpdated: 0,
    rowsRejected: 0,
    rowsMissing: 0,
    errorMessage: null,
    startedAt: '2026-06-12T12:00:00Z',
    finishedAt: status === 'RUNNING' ? null : '2026-06-12T12:00:04Z',
    ...overrides,
  };
}

describe('MarketDataPage', () => {
  let fixture: ComponentFixture<MarketDataPage>;
  let http: HttpTestingController;

  function flushRuns(runs: SyncRun[]): void {
    http
      .expectOne((r) => r.url === RUNS_URL)
      .flush({
        success: true,
        data: runs,
        meta: { page: 0, size: 10, totalElements: runs.length, totalPages: 1 },
        timestamp: 't',
      });
    fixture.detectChanges();
  }

  function text(): string {
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  function syncButton(): HTMLButtonElement {
    return (fixture.nativeElement as HTMLElement).querySelector('.provider__action button') as HTMLButtonElement;
  }

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(MarketDataPage);
    fixture.detectChanges();
    http
      .expectOne('/api/v1/admin/market-data/provider')
      .flush({ success: true, data: { id: 'mock', sampleData: true, intraday: false, liveQuotes: false }, timestamp: 't' });
  });

  afterEach(() => {
    fixture.destroy();
    http.verify();
    vi.useRealTimers();
  });

  it('says that the provider serves sample data', () => {
    flushRuns([]);

    expect(text()).toContain('mock');
    expect(text()).toContain('They are not real market data.');
    expect(text()).toContain('No sync has run yet.');
  });

  it('shows what a finished run did and does not poll', () => {
    flushRuns([run('PARTIAL', { stocksSucceeded: 32, stocksFailed: 1, errorMessage: 'INFY: timeout', rowsMissing: 2 })]);

    expect(text()).toContain('Partly failed');
    expect(text()).toContain('32 of 33');
    expect(text()).toContain('INFY: timeout');
    expect(text()).toContain('2 trading day(s) without prices');
    expect(text()).toContain('took 4 s');
    expect(syncButton().disabled).toBe(false);

    vi.advanceTimersByTime(POLL_INTERVAL_MS * 3);
    http.expectNone((r) => r.url === RUNS_URL);
  });

  it('refreshes the list while a run is in progress and stops when it has finished', () => {
    flushRuns([run('RUNNING')]);
    expect(text()).toContain('Running');
    expect(syncButton().disabled).toBe(true);

    vi.advanceTimersByTime(POLL_INTERVAL_MS);
    flushRuns([run('RUNNING')]);

    vi.advanceTimersByTime(POLL_INTERVAL_MS);
    flushRuns([run('SUCCESS')]);
    expect(text()).toContain('Completed');
    expect(syncButton().disabled).toBe(false);

    vi.advanceTimersByTime(POLL_INTERVAL_MS * 3);
    http.expectNone((r) => r.url === RUNS_URL);
  });

  it('starts a sync and then shows the new run', () => {
    flushRuns([]);

    syncButton().click();
    http.expectOne({ method: 'POST', url: '/api/v1/admin/market-data/sync' }).flush({
      success: true,
      data: run('RUNNING'),
      timestamp: 't',
    });
    flushRuns([run('RUNNING')]);

    expect(text()).toContain('Running');
    flushAfterPoll();
  });

  it('reports a refused sync and keeps the page usable', () => {
    flushRuns([]);

    syncButton().click();
    http.expectOne({ method: 'POST', url: '/api/v1/admin/market-data/sync' }).flush(
      { success: false, error: { code: 'CONFLICT', message: 'A market data sync is already running.' }, timestamp: 't' },
      { status: 409, statusText: 'Conflict' },
    );
    flushRuns([]);

    expect(document.body.textContent).toContain('A market data sync is already running.');
    expect(syncButton().disabled).toBe(false);
  });

  /** Lets the pending poll fire and answers it with a finished run, so no request is left open. */
  function flushAfterPoll(): void {
    vi.advanceTimersByTime(POLL_INTERVAL_MS);
    flushRuns([run('SUCCESS')]);
  }
});

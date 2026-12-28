import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { describe, expect, it } from 'vitest';
import { DashboardApi } from './dashboard.api';
import { breadthShares, sectorBars } from './dashboard.models';

describe('dashboard', () => {
  it('scales sector bars to the largest move and puts them on the side of their sign', () => {
    const bars = sectorBars([
      { sector: 'Banking', stocks: 6, advancing: 4, declining: 2, averageChangePercent: 2 },
      { sector: 'Energy', stocks: 1, advancing: 0, declining: 0, averageChangePercent: 0 },
      { sector: 'Metals', stocks: 3, advancing: 0, declining: 3, averageChangePercent: -4 },
    ]);

    expect(bars.map((bar) => [bar.side, bar.length])).toEqual([
      ['up', 50],
      ['flat', 0],
      ['down', 100],
    ]);
    expect(bars[0].tooltip).toBe('Banking: average of 6 stocks (4 up, 2 down)');
    expect(bars[1].tooltip).toBe('Energy: average of 1 stock (0 up, 0 down, 1 unchanged)');
  });

  it('draws no bars on a day without any move', () => {
    expect(sectorBars([{ sector: 'A', stocks: 2, advancing: 0, declining: 0, averageChangePercent: 0 }])[0].length).toBe(0);
    expect(sectorBars([])).toEqual([]);
  });

  it('splits the breadth bar by the number of stocks', () => {
    expect(breadthShares({ advancing: 6, declining: 3, unchanged: 1, withoutChange: 5 })).toEqual({
      advancing: 60,
      unchanged: 10,
      declining: 30,
    });
    expect(breadthShares({ advancing: 0, declining: 0, unchanged: 0, withoutChange: 2 })).toEqual({
      advancing: 0,
      unchanged: 0,
      declining: 0,
    });
  });

  it('loads the dashboard from the API', () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    TestBed.inject(DashboardApi).get().subscribe();
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/dashboard').flush({ success: true, data: {}, timestamp: 't' });
    http.verify();
  });
});

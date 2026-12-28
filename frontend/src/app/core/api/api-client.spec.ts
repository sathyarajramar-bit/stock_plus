import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { ApiClient } from './api-client';
import { apiErrorInterceptor } from './api-error.interceptor';
import { ApiException } from './api.models';

describe('ApiClient', () => {
  let api: ApiClient;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([apiErrorInterceptor])), provideHttpClientTesting()],
    });
    api = TestBed.inject(ApiClient);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('prefixes the versioned base path and returns the payload without the envelope', async () => {
    const result = firstValueFrom(api.get<{ name: string }>('/system/info'));

    http.expectOne('/api/v1/system/info').flush({ success: true, data: { name: 'stockpulse' }, timestamp: 't' });

    expect(await result).toEqual({ name: 'stockpulse' });
  });

  it('sends only the query parameters that have a value', () => {
    api.get('stocks', { q: 'INFY', sector: '', page: 0, active: undefined }).subscribe();

    const request = http.expectOne((r) => r.url === '/api/v1/stocks');
    expect(request.request.params.keys().sort()).toEqual(['page', 'q']);
    expect(request.request.params.get('page')).toBe('0');
    request.flush({ success: true, data: [], timestamp: 't' });
  });

  it('returns items together with pagination details for a paged call', async () => {
    const result = firstValueFrom(api.getPage<string>('stocks'));
    const meta = { page: 0, size: 2, totalElements: 5, totalPages: 3 };

    http.expectOne('/api/v1/stocks').flush({ success: true, data: ['INFY', 'TCS'], meta, timestamp: 't' });

    expect(await result).toEqual({ items: ['INFY', 'TCS'], meta });
  });

  it('fails with the server error code when the server rejects the call', async () => {
    const result = firstValueFrom(api.post('stocks', {}));

    http
      .expectOne('/api/v1/stocks')
      .flush(
        { success: false, error: { code: 'CONFLICT', message: 'Already exists' }, timestamp: 't' },
        { status: 409, statusText: 'Conflict' },
      );

    await expect(result).rejects.toMatchObject({ code: 'CONFLICT', status: 409, message: 'Already exists' });
  });

  it('rejects a 200 response that is not a success envelope', async () => {
    const result = firstValueFrom(api.get('system/info'));

    http.expectOne('/api/v1/system/info').flush({ hello: 'world' });

    await expect(result).rejects.toBeInstanceOf(ApiException);
  });
});

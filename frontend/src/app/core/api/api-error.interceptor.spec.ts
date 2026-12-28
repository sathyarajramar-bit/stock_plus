import { HttpErrorResponse } from '@angular/common/http';
import { describe, expect, it } from 'vitest';
import { toApiException } from './api-error.interceptor';
import { ApiException } from './api.models';

describe('toApiException', () => {
  it('uses the code, message, details and request id of the error envelope', () => {
    const error = new HttpErrorResponse({
      status: 400,
      error: {
        success: false,
        error: {
          code: 'VALIDATION_FAILED',
          message: 'Request validation failed',
          details: [{ field: 'email', message: 'must not be blank' }],
          requestId: 'req-1',
        },
      },
    });

    const result = toApiException(error);

    expect(result.status).toBe(400);
    expect(result.code).toBe('VALIDATION_FAILED');
    expect(result.message).toBe('Request validation failed');
    expect(result.details).toEqual([{ field: 'email', message: 'must not be blank' }]);
    expect(result.requestId).toBe('req-1');
    expect(result.isNetworkError).toBe(false);
  });

  it('reports an unreachable server as a network error', () => {
    const result = toApiException(new HttpErrorResponse({ status: 0 }));

    expect(result.isNetworkError).toBe(true);
    expect(result.message).toBe('Cannot reach the StockPulse server.');
  });

  it('does not trust a body that is not the envelope', () => {
    const result = toApiException(new HttpErrorResponse({ status: 502, error: '<html>Bad Gateway</html>' }));

    expect(result.code).toBe('UNEXPECTED_RESPONSE');
    expect(result.status).toBe(502);
  });

  it('passes an ApiException through unchanged', () => {
    const original = new ApiException(409, 'CONFLICT', 'Already exists');

    expect(toApiException(original)).toBe(original);
  });

  it('wraps anything else as an unknown error', () => {
    expect(toApiException(new TypeError('boom')).code).toBe('UNKNOWN_ERROR');
  });
});

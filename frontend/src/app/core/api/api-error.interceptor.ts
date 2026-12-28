import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { catchError, throwError } from 'rxjs';
import { ApiException, ApiResponse, NETWORK_ERROR } from './api.models';

/** Converts every failed HTTP call into an {@link ApiException}. */
export const apiErrorInterceptor: HttpInterceptorFn = (request, next) =>
  next(request).pipe(catchError((error: unknown) => throwError(() => toApiException(error))));

export function toApiException(error: unknown): ApiException {
  if (error instanceof ApiException) {
    return error;
  }
  if (!(error instanceof HttpErrorResponse)) {
    return new ApiException(0, 'UNKNOWN_ERROR', 'Something went wrong. Please try again.');
  }
  if (error.status === 0) {
    return new ApiException(0, NETWORK_ERROR, 'Cannot reach the StockPulse server.');
  }
  const body = error.error as Partial<ApiResponse<unknown>> | null;
  if (body && typeof body === 'object' && body.error?.code) {
    const { code, message, details, requestId } = body.error;
    return new ApiException(error.status, code, message, details ?? [], requestId);
  }
  // Not our envelope: a proxy or gateway answered instead of the application.
  return new ApiException(error.status, 'UNEXPECTED_RESPONSE', `The server returned an unexpected response (${error.status}).`);
}

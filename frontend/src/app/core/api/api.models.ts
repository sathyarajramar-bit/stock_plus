/** The JSON envelope every StockPulse endpoint returns. */
export interface ApiResponse<T> {
  success: boolean;
  data?: T;
  error?: ApiErrorBody;
  meta?: PageMeta;
  timestamp: string;
}

export interface ApiErrorBody {
  code: string;
  message: string;
  details?: FieldViolation[];
  requestId?: string;
}

export interface FieldViolation {
  field: string;
  message: string;
}

/** Pagination details; `page` is zero-based. */
export interface PageMeta {
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface Page<T> {
  items: T[];
  meta: PageMeta;
}

/** A payload that is one page of a larger result, with the details of that page. */
export interface Paged<T> {
  data: T;
  meta: PageMeta;
}

/** Error code used when the server could not be reached at all. */
export const NETWORK_ERROR = 'NETWORK_ERROR';

/**
 * The one error type the rest of the application handles, whatever went wrong
 * underneath (server-side rule, validation, network, unexpected response).
 */
export class ApiException extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly details: FieldViolation[] = [],
    readonly requestId?: string,
  ) {
    super(message);
    this.name = 'ApiException';
  }

  get isNetworkError(): boolean {
    return this.code === NETWORK_ERROR;
  }
}

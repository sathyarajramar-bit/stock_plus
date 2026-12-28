import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { ApiException, ApiResponse, Page, Paged } from './api.models';

export type QueryParams = Record<string, string | number | boolean | null | undefined>;

/**
 * The only place that knows the API base path and the response envelope.
 * Feature services call it and receive plain payloads.
 */
@Injectable({ providedIn: 'root' })
export class ApiClient {
  private static readonly BASE_PATH = '/api/v1';

  private readonly http = inject(HttpClient);

  get<T>(path: string, params?: QueryParams): Observable<T> {
    return this.http.get<ApiResponse<T>>(this.url(path), { params: toHttpParams(params) }).pipe(map(unwrap));
  }

  getPage<T>(path: string, params?: QueryParams): Observable<Page<T>> {
    return this.http.get<ApiResponse<T[]>>(this.url(path), { params: toHttpParams(params) }).pipe(
      map((response) => {
        if (!response.meta) {
          throw unexpected();
        }
        return { items: unwrap(response), meta: response.meta };
      }),
    );
  }

  /** For an endpoint whose payload is an object that holds one page of a larger result. */
  getPaged<T>(path: string, params?: QueryParams): Observable<Paged<T>> {
    return this.http.get<ApiResponse<T>>(this.url(path), { params: toHttpParams(params) }).pipe(
      map((response) => {
        if (!response.meta) {
          throw unexpected();
        }
        return { data: unwrap(response), meta: response.meta };
      }),
    );
  }

  post<T>(path: string, body: unknown, headers?: Record<string, string>): Observable<T> {
    return this.http.post<ApiResponse<T>>(this.url(path), body, { headers }).pipe(map(unwrap));
  }

  /** For a request with a body whose answer is an object that holds one page of a larger result. */
  postPaged<T>(path: string, body: unknown, params?: QueryParams): Observable<Paged<T>> {
    return this.http.post<ApiResponse<T>>(this.url(path), body, { params: toHttpParams(params) }).pipe(
      map((response) => {
        if (!response.meta) {
          throw unexpected();
        }
        return { data: unwrap(response), meta: response.meta };
      }),
    );
  }

  put<T>(path: string, body: unknown): Observable<T> {
    return this.http.put<ApiResponse<T>>(this.url(path), body).pipe(map(unwrap));
  }

  delete<T = void>(path: string): Observable<T> {
    return this.http.delete<ApiResponse<T>>(this.url(path)).pipe(map(unwrap));
  }

  private url(path: string): string {
    return `${ApiClient.BASE_PATH}/${path.replace(/^\/+/, '')}`;
  }
}

function unwrap<T>(response: ApiResponse<T>): T {
  if (!response || response.success !== true) {
    throw unexpected();
  }
  return response.data as T;
}

function unexpected(): ApiException {
  return new ApiException(200, 'UNEXPECTED_RESPONSE', 'The server returned an unexpected response.');
}

function toHttpParams(params?: QueryParams): HttpParams {
  let httpParams = new HttpParams();
  for (const [key, value] of Object.entries(params ?? {})) {
    if (value !== null && value !== undefined && value !== '') {
      httpParams = httpParams.set(key, String(value));
    }
  }
  return httpParams;
}

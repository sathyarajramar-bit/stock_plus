import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiClient } from '../../core/api/api-client';
import { Page } from '../../core/api/api.models';
import { Portfolio, PortfolioSummary, Transaction, TransactionRequest } from './portfolio.models';

@Injectable({ providedIn: 'root' })
export class PortfolioApi {
  private readonly api = inject(ApiClient);

  list(): Observable<PortfolioSummary[]> {
    return this.api.get<PortfolioSummary[]>('portfolios');
  }

  get(id: number): Observable<Portfolio> {
    return this.api.get<Portfolio>(`portfolios/${id}`);
  }

  create(draft: { name: string; description: string }): Observable<Portfolio> {
    return this.api.post<Portfolio>('portfolios', draft);
  }

  update(id: number, draft: { name: string; description: string }): Observable<Portfolio> {
    return this.api.put<Portfolio>(`portfolios/${id}`, draft);
  }

  delete(id: number): Observable<void> {
    return this.api.delete(`portfolios/${id}`);
  }

  /** Newest first. */
  transactions(id: number, page: number, size: number): Observable<Page<Transaction>> {
    return this.api.getPage<Transaction>(`portfolios/${id}/transactions`, { page, size });
  }

  addTransaction(id: number, request: TransactionRequest): Observable<Transaction> {
    return this.api.post<Transaction>(`portfolios/${id}/transactions`, request);
  }

  deleteTransaction(id: number, transactionId: number): Observable<void> {
    return this.api.delete(`portfolios/${id}/transactions/${transactionId}`);
  }
}

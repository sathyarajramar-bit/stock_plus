import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiClient } from '../../core/api/api-client';
import { Paged } from '../../core/api/api.models';
import {
  Classification,
  ScoreRanking,
  ScoringProfile,
  ScoringProfileRequest,
  ScoringProfileUpdate,
  StockScore,
} from './scores.models';

@Injectable({ providedIn: 'root' })
export class ScoresApi {
  private readonly api = inject(ApiClient);

  /**
   * Scores of all stocks on the latest scored day, highest first.
   *
   * @param classification a classification, or an empty string for all
   */
  ranking(classification: Classification | '', page: number, size: number): Observable<Paged<ScoreRanking>> {
    return this.api.getPaged<ScoreRanking>('scores', { classification, page, size });
  }

  latest(symbol: string): Observable<StockScore> {
    return this.api.get<StockScore>(`stocks/${encodeURIComponent(symbol)}/score`);
  }

  methodology(): Observable<ScoringProfile> {
    return this.api.get<ScoringProfile>('scores/methodology');
  }

  /** Administrators only. Every stored score is recalculated before the answer arrives. */
  updateProfile(request: ScoringProfileRequest): Observable<ScoringProfileUpdate> {
    return this.api.put<ScoringProfileUpdate>('admin/scoring/profile', request);
  }
}

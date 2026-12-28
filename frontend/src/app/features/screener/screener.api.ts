import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiClient } from '../../core/api/api-client';
import { Paged } from '../../core/api/api.models';
import { SaveScreenRequest, SavedScreen, ScreenCatalogue, ScreenRun, ScreenRunRequest } from './screener.models';

@Injectable({ providedIn: 'root' })
export class ScreenerApi {
  private readonly api = inject(ApiClient);

  /** The fields, operators and patterns a screen can use, the limits, and example screens. */
  catalogue(): Observable<ScreenCatalogue> {
    return this.api.get<ScreenCatalogue>('screens/catalogue');
  }

  /** Runs a screen over all active stocks and returns one page of the matches. */
  run(request: ScreenRunRequest, page: number, size: number): Observable<Paged<ScreenRun>> {
    return this.api.postPaged<ScreenRun>('screens/run', request, { page, size });
  }

  /** The signed-in user's saved screens, by name. */
  saved(): Observable<SavedScreen[]> {
    return this.api.get<SavedScreen[]>('screens');
  }

  create(request: SaveScreenRequest): Observable<SavedScreen> {
    return this.api.post<SavedScreen>('screens', request);
  }

  update(id: number, request: SaveScreenRequest): Observable<SavedScreen> {
    return this.api.put<SavedScreen>(`screens/${id}`, request);
  }

  remove(id: number): Observable<void> {
    return this.api.delete(`screens/${id}`);
  }
}

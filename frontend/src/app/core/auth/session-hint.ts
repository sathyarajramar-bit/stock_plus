import { Injectable } from '@angular/core';

const STORAGE_KEY = 'stockpulse.session';

/**
 * Remembers that this browser has signed in, and nothing else.
 *
 * The refresh token itself is an HttpOnly cookie that no script can read, so the page cannot
 * tell whether there is a session to continue. This mark saves a pointless request at start-up
 * for visitors who never signed in. It is not a credential: setting it by hand achieves nothing.
 *
 * Every read goes to the storage, because another tab may have signed in or out in the meantime.
 */
@Injectable({ providedIn: 'root' })
export class SessionHint {
  isSet(): boolean {
    try {
      return localStorage.getItem(STORAGE_KEY) !== null;
    } catch {
      return false;
    }
  }

  set(): void {
    try {
      localStorage.setItem(STORAGE_KEY, '1');
    } catch {
      // Storage blocked: the session works until the page is reloaded.
    }
  }

  clear(): void {
    try {
      localStorage.removeItem(STORAGE_KEY);
    } catch {
      // Nothing was stored.
    }
  }
}

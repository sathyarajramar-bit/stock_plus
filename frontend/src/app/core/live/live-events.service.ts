import { Injectable, inject, signal } from '@angular/core';
import { Observable, firstValueFrom, of, share } from 'rxjs';
import { AuthService } from '../auth/auth.service';

/** A message from the server's events WebSocket. */
export interface LiveEvent {
  type: 'READY' | 'DATA_UPDATED';
  /** DATA_UPDATED: what finished. */
  source?: 'MARKET_DATA_SYNC' | 'ANALYSIS';
  tradeDate?: string;
  at: string;
}

/** Waits before the first, second, … attempt to connect again; the last value repeats. */
export const RECONNECT_DELAYS_MS = [2000, 5000, 15000, 30000];

/** Creates the socket; replaced in tests. */
export type SocketFactory = (url: string) => WebSocket;

/**
 * Tells the application when the server has new data, over a WebSocket.
 *
 * The connection exists only while something is subscribed to {@link events}.
 * It authenticates with the access token in its first message, and connects
 * again by itself, with a fresh token, when the connection is lost or the
 * server closes it because the token expired.
 */
@Injectable({ providedIn: 'root' })
export class LiveEventsService {
  private readonly auth = inject(AuthService);

  private readonly _connected = signal(false);
  /** True while the server has accepted the connection and will send events. */
  readonly connected = this._connected.asReadonly();

  /** For tests. */
  socketFactory: SocketFactory = (url) => new WebSocket(url);

  /** "Data changed" events. Subscribing connects; the last unsubscribe disconnects. */
  readonly events: Observable<LiveEvent> = new Observable<LiveEvent>((subscriber) => {
    let socket: WebSocket | null = null;
    let timer: ReturnType<typeof setTimeout> | null = null;
    let attempt = 0;
    let stopped = false;

    const scheduleReconnect = (): void => {
      if (stopped) {
        return;
      }
      const delay = RECONNECT_DELAYS_MS[Math.min(attempt, RECONNECT_DELAYS_MS.length - 1)];
      attempt++;
      timer = setTimeout(() => void connect(), delay);
    };

    const connect = async (): Promise<void> => {
      let token: string | null;
      try {
        token = await this.currentToken();
      } catch {
        token = null;
      }
      if (stopped) {
        return;
      }
      if (!token) {
        // Signed out, or the session could not be renewed: there is nobody to connect as.
        scheduleReconnect();
        return;
      }
      const current = this.socketFactory(eventsUrl());
      socket = current;
      current.onopen = () => current.send(JSON.stringify({ type: 'auth', token }));
      current.onmessage = (message: MessageEvent) => {
        const event = parse(message.data);
        if (!event) {
          return;
        }
        if (event.type === 'READY') {
          attempt = 0;
          this._connected.set(true);
        } else {
          subscriber.next(event);
        }
      };
      current.onclose = () => {
        if (socket === current) {
          socket = null;
          this._connected.set(false);
          // The token that was just used may be the reason; the next attempt gets a new one.
          this.tokenUsed = token;
          scheduleReconnect();
        }
      };
      // An error is always followed by a close, which is where reconnecting happens.
      current.onerror = () => undefined;
    };

    void connect();

    return () => {
      stopped = true;
      if (timer) {
        clearTimeout(timer);
      }
      const open = socket;
      socket = null;
      open?.close();
      this._connected.set(false);
    };
  }).pipe(share());

  /** The token of the connection that was closed last; it is not used a second time. */
  private tokenUsed: string | null = null;

  private currentToken(): Promise<string | null> {
    const token = this.auth.getAccessToken();
    if (token && token !== this.tokenUsed) {
      return firstValueFrom(of(token));
    }
    if (!this.auth.isAuthenticated()) {
      return Promise.resolve(null);
    }
    return firstValueFrom(this.auth.refreshAccessToken());
  }
}

function eventsUrl(): string {
  const scheme = location.protocol === 'https:' ? 'wss:' : 'ws:';
  return `${scheme}//${location.host}/ws/events`;
}

function parse(data: unknown): LiveEvent | null {
  if (typeof data !== 'string') {
    return null;
  }
  try {
    const event = JSON.parse(data) as LiveEvent;
    return event && (event.type === 'READY' || event.type === 'DATA_UPDATED') ? event : null;
  } catch {
    return null;
  }
}

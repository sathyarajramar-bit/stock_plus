import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from '../auth/auth.service';
import { LiveEvent, LiveEventsService } from './live-events.service';

class FakeSocket {
  sent: string[] = [];
  closed = false;
  onopen: (() => void) | null = null;
  onmessage: ((message: { data: unknown }) => void) | null = null;
  onclose: (() => void) | null = null;
  onerror: (() => void) | null = null;

  constructor(readonly url: string) {}

  send(text: string): void {
    this.sent.push(text);
  }

  close(): void {
    this.closed = true;
  }

  /** The server accepts the connection and the token. */
  accept(): void {
    this.onopen?.();
    this.onmessage?.({ data: JSON.stringify({ type: 'READY', at: 't' }) });
  }

  /** The server or the network ends the connection. */
  drop(): void {
    this.onclose?.();
  }
}

describe('LiveEventsService', () => {
  let service: LiveEventsService;
  let sockets: FakeSocket[];
  let token: string | null;
  let signedIn: boolean;
  let refreshes: number;

  beforeEach(() => {
    vi.useFakeTimers();
    sockets = [];
    token = 'token-1';
    signedIn = true;
    refreshes = 0;
    TestBed.configureTestingModule({
      providers: [
        {
          provide: AuthService,
          useValue: {
            getAccessToken: () => token,
            isAuthenticated: () => signedIn,
            refreshAccessToken: () => {
              refreshes++;
              token = `token-${refreshes + 1}`;
              return of(token);
            },
          },
        },
      ],
    });
    service = TestBed.inject(LiveEventsService);
    service.socketFactory = (url) => {
      const socket = new FakeSocket(url);
      sockets.push(socket);
      return socket as unknown as WebSocket;
    };
  });

  afterEach(() => vi.useRealTimers());

  it('connects on the first subscription and authenticates with the access token', async () => {
    const subscription = service.events.subscribe();
    await vi.advanceTimersByTimeAsync(0);

    expect(sockets).toHaveLength(1);
    expect(sockets[0].url).toMatch(/^ws:\/\/.+\/ws\/events$/);
    expect(service.connected()).toBe(false);

    sockets[0].accept();

    expect(JSON.parse(sockets[0].sent[0])).toEqual({ type: 'auth', token: 'token-1' });
    expect(service.connected()).toBe(true);
    subscription.unsubscribe();
  });

  it('passes on data events and nothing else', async () => {
    const received: LiveEvent[] = [];
    const subscription = service.events.subscribe((event) => received.push(event));
    await vi.advanceTimersByTimeAsync(0);
    sockets[0].accept();

    sockets[0].onmessage?.({ data: JSON.stringify({ type: 'DATA_UPDATED', source: 'ANALYSIS', at: 't' }) });
    sockets[0].onmessage?.({ data: 'not json' });
    sockets[0].onmessage?.({ data: JSON.stringify({ type: 'SOMETHING_ELSE' }) });

    expect(received).toEqual([{ type: 'DATA_UPDATED', source: 'ANALYSIS', at: 't' }]);
    subscription.unsubscribe();
  });

  it('shares one connection between subscribers and closes it with the last one', async () => {
    const first = service.events.subscribe();
    const second = service.events.subscribe();
    await vi.advanceTimersByTimeAsync(0);
    sockets[0].accept();

    expect(sockets).toHaveLength(1);
    first.unsubscribe();
    expect(sockets[0].closed).toBe(false);
    second.unsubscribe();

    expect(sockets[0].closed).toBe(true);
    expect(service.connected()).toBe(false);
  });

  it('connects again with a fresh token after the connection is lost', async () => {
    const subscription = service.events.subscribe();
    await vi.advanceTimersByTimeAsync(0);
    sockets[0].accept();

    sockets[0].drop();
    expect(service.connected()).toBe(false);
    await vi.advanceTimersByTimeAsync(1999);
    expect(sockets).toHaveLength(1);
    await vi.advanceTimersByTimeAsync(1);

    expect(sockets).toHaveLength(2);
    expect(refreshes).toBe(1);
    sockets[1].accept();
    expect(JSON.parse(sockets[1].sent[0]).token).toBe('token-2');
    expect(service.connected()).toBe(true);
    subscription.unsubscribe();
  });

  it('waits longer after each failed attempt', async () => {
    const subscription = service.events.subscribe();
    await vi.advanceTimersByTimeAsync(0);

    sockets[0].drop();
    await vi.advanceTimersByTimeAsync(2000);
    expect(sockets).toHaveLength(2);
    sockets[1].drop();
    await vi.advanceTimersByTimeAsync(4999);
    expect(sockets).toHaveLength(2);
    await vi.advanceTimersByTimeAsync(1);
    expect(sockets).toHaveLength(3);
    subscription.unsubscribe();
  });

  it('does not connect while nobody is signed in', async () => {
    token = null;
    signedIn = false;
    const subscription = service.events.subscribe();
    await vi.advanceTimersByTimeAsync(10000);

    expect(sockets).toHaveLength(0);
    expect(refreshes).toBe(0);
    subscription.unsubscribe();
  });

  it('stops reconnecting once nobody listens', async () => {
    const subscription = service.events.subscribe();
    await vi.advanceTimersByTimeAsync(0);
    sockets[0].drop();
    subscription.unsubscribe();

    await vi.advanceTimersByTimeAsync(60000);

    expect(sockets).toHaveLength(1);
  });
});

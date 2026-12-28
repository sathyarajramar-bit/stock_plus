package com.stockpulse.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.stockpulse.live.dto.LiveEvent;
import com.stockpulse.live.service.LiveEventsHandler;
import com.stockpulse.support.TestFixtures.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.json.JsonMapper;

class LiveEventsHandlerTest {

    private static final Instant NOW = Instant.parse("2026-06-12T12:00:00Z");

    private final MutableClock clock = new MutableClock(NOW);
    private final JwtDecoder decoder = mock(JwtDecoder.class);
    private LiveEventsHandler handler;

    @BeforeEach
    void setUp() {
        handler = new LiveEventsHandler(decoder, JsonMapper.builder().build(), clock);
        when(decoder.decode("good")).thenReturn(Jwt.withTokenValue("good").header("alg", "HS256").subject("42")
                .issuedAt(NOW).expiresAt(NOW.plus(Duration.ofMinutes(15))).build());
        when(decoder.decode("bad")).thenThrow(new BadJwtException("bad"));
    }

    @Test
    void aConnectionReceivesNothingUntilItHasAuthenticated() throws Exception {
        WebSocketSession session = session("s1");
        handler.afterConnectionEstablished(session);

        handler.broadcast(LiveEvent.dataUpdated("ANALYSIS", LocalDate.of(2026, 6, 12), NOW));

        verify(session, never()).sendMessage(any());
        assertThat(handler.authenticatedConnections()).isZero();
    }

    @Test
    void afterAValidTokenTheConnectionIsReadyAndReceivesEvents() throws Exception {
        WebSocketSession session = session("s1");
        handler.afterConnectionEstablished(session);

        handler.handleMessage(session, new TextMessage("{\"type\":\"auth\",\"token\":\"good\"}"));
        handler.broadcast(LiveEvent.dataUpdated("ANALYSIS", LocalDate.of(2026, 6, 12), NOW));

        ArgumentCaptor<WebSocketMessage<?>> sent = ArgumentCaptor.forClass(WebSocketMessage.class);
        verify(session, org.mockito.Mockito.times(2)).sendMessage(sent.capture());
        assertThat(sent.getAllValues().get(0).getPayload().toString())
                .isEqualTo("{\"type\":\"READY\",\"at\":\"2026-06-12T12:00:00Z\"}");
        assertThat(sent.getAllValues().get(1).getPayload().toString()).isEqualTo("{\"type\":\"DATA_UPDATED\","
                + "\"source\":\"ANALYSIS\",\"tradeDate\":\"2026-06-12\",\"at\":\"2026-06-12T12:00:00Z\"}");
        assertThat(handler.authenticatedConnections()).isEqualTo(1);
    }

    @Test
    void anInvalidTokenClosesTheConnection() throws Exception {
        WebSocketSession session = session("s1");
        handler.afterConnectionEstablished(session);

        handler.handleMessage(session, new TextMessage("{\"type\":\"auth\",\"token\":\"bad\"}"));

        ArgumentCaptor<CloseStatus> status = ArgumentCaptor.forClass(CloseStatus.class);
        verify(session).close(status.capture());
        assertThat(status.getValue().getCode()).isEqualTo(CloseStatus.POLICY_VIOLATION.getCode());
        handler.broadcast(LiveEvent.dataUpdated("ANALYSIS", null, NOW));
        verify(session, never()).sendMessage(any());
    }

    @Test
    void anythingButAnAuthenticationMessageClosesAnUnauthenticatedConnection() throws Exception {
        for (String payload : new String[] {"hello", "{\"type\":\"subscribe\"}", "{\"type\":\"auth\"}", "[1]"}) {
            WebSocketSession session = session("s-" + payload.hashCode());
            handler.afterConnectionEstablished(session);

            handler.handleMessage(session, new TextMessage(payload));

            verify(session).close(any(CloseStatus.class));
        }
        assertThat(handler.authenticatedConnections()).isZero();
    }

    @Test
    void aConnectionThatDoesNotAuthenticateInTimeIsClosed() throws Exception {
        WebSocketSession slow = session("slow");
        WebSocketSession ready = session("ready");
        handler.afterConnectionEstablished(slow);
        handler.afterConnectionEstablished(ready);
        handler.handleMessage(ready, new TextMessage("{\"type\":\"auth\",\"token\":\"good\"}"));

        clock.advance(Duration.ofSeconds(9));
        handler.closeStaleConnections();
        verify(slow, never()).close(any(CloseStatus.class));

        clock.advance(Duration.ofSeconds(2));
        handler.closeStaleConnections();
        verify(slow).close(any(CloseStatus.class));
        verify(ready, never()).close(any(CloseStatus.class));
    }

    @Test
    void aConnectionIsClosedWhenItsTokenExpires() throws Exception {
        WebSocketSession session = session("s1");
        handler.afterConnectionEstablished(session);
        handler.handleMessage(session, new TextMessage("{\"type\":\"auth\",\"token\":\"good\"}"));

        clock.advance(Duration.ofMinutes(16));
        handler.closeStaleConnections();

        verify(session).close(any(CloseStatus.class));
        assertThat(handler.authenticatedConnections()).isZero();
    }

    @Test
    void aClosedConnectionIsForgotten() throws Exception {
        WebSocketSession session = session("s1");
        handler.afterConnectionEstablished(session);
        handler.handleMessage(session, new TextMessage("{\"type\":\"auth\",\"token\":\"good\"}"));

        handler.afterConnectionClosed(session, CloseStatus.NORMAL);

        assertThat(handler.authenticatedConnections()).isZero();
    }

    private static WebSocketSession session(String id) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(id);
        when(session.isOpen()).thenReturn(true);
        return session;
    }
}

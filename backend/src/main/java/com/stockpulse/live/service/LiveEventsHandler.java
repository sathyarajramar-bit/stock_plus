package com.stockpulse.live.service;

import com.stockpulse.live.dto.LiveEvent;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The events WebSocket: tells connected clients when stored data has changed,
 * so that an open dashboard can reload instead of polling.
 *
 * <p>A browser cannot send an Authorization header with a WebSocket handshake,
 * so a client authenticates in its first message, {@code {"type":"auth","token":"<access token>"}}.
 * Until then a connection receives nothing, and it is closed if the message
 * does not arrive in time or the token is not valid. A connection is also
 * closed when its token expires; the client connects again with a fresh one.
 * Events carry no data beyond "something changed": the client reads the
 * changed data through the REST API, with its usual authorisation.
 */
@Component
public class LiveEventsHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(LiveEventsHandler.class);

    static final Duration AUTH_TIMEOUT = Duration.ofSeconds(10);
    static final int MAX_CONNECTIONS = 500;
    private static final int SEND_TIME_LIMIT_MS = 5_000;
    private static final int SEND_BUFFER_LIMIT_BYTES = 64 * 1024;
    private static final int MAX_MESSAGE_LENGTH = 8 * 1024;

    private final Map<String, Connection> connections = new ConcurrentHashMap<>();
    private final JwtDecoder jwtDecoder;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public LiveEventsHandler(JwtDecoder jwtDecoder, JsonMapper jsonMapper, Clock clock) {
        this.jwtDecoder = jwtDecoder;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws IOException {
        if (connections.size() >= MAX_CONNECTIONS) {
            session.close(CloseStatus.SERVICE_OVERLOAD);
            return;
        }
        // The decorator makes sending safe from several threads and drops a client that does not keep up.
        WebSocketSession safe = new ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS,
                SEND_BUFFER_LIMIT_BYTES);
        connections.put(session.getId(), new Connection(safe, clock.instant()));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        Connection connection = connections.get(session.getId());
        if (connection == null) {
            return;
        }
        if (connection.authenticated() || message.getPayloadLength() > MAX_MESSAGE_LENGTH) {
            // Authenticated clients have nothing to say; whatever they send is ignored.
            return;
        }
        String token = tokenOf(message.getPayload());
        if (token == null) {
            close(connection, CloseStatus.POLICY_VIOLATION.withReason("Authentication expected"));
            return;
        }
        try {
            Jwt jwt = jwtDecoder.decode(token);
            connection.authenticate(jwt.getSubject(), jwt.getExpiresAt());
            send(connection, LiveEvent.ready(clock.instant()));
        } catch (JwtException e) {
            close(connection, CloseStatus.POLICY_VIOLATION.withReason("Invalid token"));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        connections.remove(session.getId());
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        connections.remove(session.getId());
    }

    /** Sends an event to every authenticated connection. */
    public void broadcast(LiveEvent event) {
        int sent = 0;
        for (Connection connection : connections.values()) {
            if (connection.authenticated() && send(connection, event)) {
                sent++;
            }
        }
        log.debug("Live event {} sent to {} connections", event.type(), sent);
    }

    /** Closes connections that did not authenticate in time or whose token has expired. */
    @Scheduled(fixedDelay = 5_000)
    public void closeStaleConnections() {
        Instant now = clock.instant();
        for (Connection connection : connections.values()) {
            if (!connection.authenticated() && connection.connectedAt().plus(AUTH_TIMEOUT).isBefore(now)) {
                close(connection, CloseStatus.POLICY_VIOLATION.withReason("Authentication timed out"));
            } else if (connection.authenticated() && connection.expiresAt() != null
                    && connection.expiresAt().isBefore(now)) {
                close(connection, CloseStatus.POLICY_VIOLATION.withReason("Token expired"));
            }
        }
    }

    public int authenticatedConnections() {
        return (int) connections.values().stream().filter(Connection::authenticated).count();
    }

    private String tokenOf(String payload) {
        try {
            JsonNode node = jsonMapper.readTree(payload);
            if (node != null && node.isObject() && "auth".equals(node.path("type").asString(""))) {
                String token = node.path("token").asString("");
                return token.isBlank() ? null : token;
            }
            return null;
        } catch (JacksonException e) {
            return null;
        }
    }

    private boolean send(Connection connection, LiveEvent event) {
        try {
            connection.session().sendMessage(new TextMessage(jsonMapper.writeValueAsString(event)));
            return true;
        } catch (IOException | RuntimeException e) {
            // A client that went away or does not keep up; the others must not suffer for it.
            close(connection, CloseStatus.SESSION_NOT_RELIABLE);
            return false;
        }
    }

    private void close(Connection connection, CloseStatus status) {
        connections.remove(connection.session().getId());
        try {
            connection.session().close(status);
        } catch (IOException | RuntimeException e) {
            log.debug("Closing a live connection failed: {}", e.getMessage());
        }
    }

    /** One client connection and whether it has proved who it is. */
    private static final class Connection {

        private final WebSocketSession session;
        private final Instant connectedAt;
        private volatile String userId;
        private volatile Instant expiresAt;

        Connection(WebSocketSession session, Instant connectedAt) {
            this.session = session;
            this.connectedAt = connectedAt;
        }

        void authenticate(String userId, Instant expiresAt) {
            this.expiresAt = expiresAt;
            this.userId = userId;
        }

        WebSocketSession session() {
            return session;
        }

        Instant connectedAt() {
            return connectedAt;
        }

        Instant expiresAt() {
            return expiresAt;
        }

        boolean authenticated() {
            return userId != null;
        }
    }
}

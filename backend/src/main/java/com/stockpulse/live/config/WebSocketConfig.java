package com.stockpulse.live.config;

import com.stockpulse.live.service.LiveEventsHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    public static final String EVENTS_PATH = "/ws/events";

    private final LiveEventsHandler handler;

    public WebSocketConfig(LiveEventsHandler handler) {
        this.handler = handler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        // Any origin may connect: a connection carries no cookie or other ambient credential, and
        // receives nothing until it has presented an access token, which another site does not have.
        registry.addHandler(handler, EVENTS_PATH).setAllowedOriginPatterns("*");
    }
}

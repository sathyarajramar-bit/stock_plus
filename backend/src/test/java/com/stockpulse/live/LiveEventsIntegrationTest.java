package com.stockpulse.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.stockpulse.analysis.entity.AnalysisTrigger;
import com.stockpulse.analysis.service.DailyAnalysisService;
import com.stockpulse.auth.entity.RoleName;
import com.stockpulse.auth.service.AuthService;
import com.stockpulse.marketdata.entity.MarketDataSyncRun;
import com.stockpulse.marketdata.entity.SyncStatus;
import com.stockpulse.marketdata.entity.SyncTrigger;
import com.stockpulse.marketdata.repository.MarketDataSyncRunRepository;
import com.stockpulse.marketdata.service.MarketDataSyncService;
import com.stockpulse.support.AbstractIntegrationTest;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/** The events WebSocket over a real connection to the running server. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LiveEventsIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Tr4ding-desk";

    @Value("${local.server.port}")
    private int port;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AuthService authService;
    @Autowired
    private MarketDataSyncService syncService;
    @Autowired
    private MarketDataSyncRunRepository runRepository;
    @Autowired
    private DailyAnalysisService analysisService;

    @Test
    void anAuthenticatedClientIsToldWhenDataChanges() throws Exception {
        Client client = connect();
        client.send("{\"type\":\"auth\",\"token\":\"" + accessToken() + "\"}");
        assertThat(client.next()).contains("\"type\":\"READY\"");

        awaitNoRunningSync();
        MarketDataSyncRun run = syncService.start(SyncTrigger.MANUAL, "test", null, null);
        syncService.execute(run.getId());

        // The analysis that follows the sync reports first, the sync itself when all its follow-up work is done.
        String first = client.next();
        assertThat(first).contains("\"type\":\"DATA_UPDATED\"").contains("\"source\":\"ANALYSIS\"")
                .contains("\"tradeDate\":\"");
        assertThat(client.next()).contains("\"type\":\"DATA_UPDATED\"").contains("\"source\":\"MARKET_DATA_SYNC\"");

        analysisService.run(AnalysisTrigger.MANUAL, "test", null);
        assertThat(client.next()).contains("\"source\":\"ANALYSIS\"");
        client.close();
    }

    @Test
    void aClientWithABadTokenIsDisconnectedAndToldNothing() throws Exception {
        Client client = connect();
        client.send("{\"type\":\"auth\",\"token\":\"not-a-token\"}");

        assertThat(client.closed.await(10, TimeUnit.SECONDS)).isTrue();
        assertThat(client.closeStatus.getCode()).isEqualTo(CloseStatus.POLICY_VIOLATION.getCode());
        assertThat(client.messages).isEmpty();
    }

    private Client connect() throws Exception {
        Client client = new Client();
        client.session = new StandardWebSocketClient()
                .execute(client, new WebSocketHttpHeaders(), URI.create("ws://localhost:" + port + "/ws/events"))
                .get(10, TimeUnit.SECONDS);
        return client;
    }

    private String accessToken() throws Exception {
        String email = "live-" + UUID.randomUUID() + "@example.com";
        authService.createUser(email, PASSWORD, "Live Tester", List.of(RoleName.USER));
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.accessToken");
    }

    private void awaitNoRunningSync() throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(60));
        while (!runRepository.findByStatus(SyncStatus.RUNNING).isEmpty()) {
            assertThat(Instant.now()).isBefore(deadline);
            Thread.sleep(100);
        }
    }

    private static final class Client extends TextWebSocketHandler {

        private final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        private final CountDownLatch closed = new CountDownLatch(1);
        private volatile CloseStatus closeStatus;
        private volatile WebSocketSession session;

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) {
            messages.add(message.getPayload());
        }

        @Override
        public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
            closeStatus = status;
            closed.countDown();
        }

        void send(String text) throws Exception {
            session.sendMessage(new TextMessage(text));
        }

        String next() throws InterruptedException {
            String message = messages.poll(120, TimeUnit.SECONDS);
            assertThat(message).as("a message within two minutes").isNotNull();
            return message;
        }

        void close() throws Exception {
            session.close();
        }
    }
}

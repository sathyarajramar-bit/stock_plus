package com.stockpulse.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.stockpulse.auth.entity.RoleName;
import com.stockpulse.auth.entity.User;
import com.stockpulse.auth.repository.UserRepository;
import com.stockpulse.auth.service.AuthService;
import com.stockpulse.support.AbstractIntegrationTest;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Exercises the whole stack: security filters, controllers, services, PostgreSQL. */
class AuthFlowIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Tr4ding-desk";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AuthService authService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void registerSignsInAndStoresThePasswordAndTokenOnlyAsHashes() throws Exception {
        String email = uniqueEmail();

        String body = register(email)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.expiresIn").value(900))
                .andExpect(jsonPath("$.data.user.email").value(email))
                .andExpect(jsonPath("$.data.user.roles[0]").value("USER"))
                .andExpect(jsonPath("$.data.user.roles.length()").value(1))
                .andExpect(jsonPath("$.data.user.passwordHash").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        User stored = userRepository.findByEmail(email).orElseThrow();
        assertThat(stored.getPasswordHash()).startsWith("$2").doesNotContain(PASSWORD);
        assertThat(stored.getCreatedBy()).isEqualTo("system");
        String refreshToken = JsonPath.read(body, "$.data.refreshToken");
        Integer rawTokenRows = jdbcTemplate.queryForObject(
                "select count(*) from refresh_tokens where token_hash = ?", Integer.class, refreshToken);
        assertThat(rawTokenRows).isZero();
    }

    @Test
    void registerValidatesItsInput() throws Exception {
        postJson("/api/v1/auth/register", """
                {"email":"not-an-email","password":"short","fullName":""}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details[*].field").value(hasItem("email")))
                .andExpect(jsonPath("$.error.details[*].field").value(hasItem("password")))
                .andExpect(jsonPath("$.error.details[*].field").value(hasItem("fullName")));
    }

    @Test
    void registeringTheSameEmailTwiceIsAConflictWhateverItsCase() throws Exception {
        String email = uniqueEmail();
        register(email).andExpect(status().isCreated());

        register(email.toUpperCase())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));
    }

    @Test
    void protectedEndpointNeedsAValidAccessToken() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.error.requestId").isNotEmpty());

        String token = accessToken(register(uniqueEmail()));
        String tampered = token.substring(0, token.length() - 3) + (token.endsWith("AAA") ? "BBB" : "AAA");
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("TOKEN_INVALID"));
    }

    @Test
    void loginThenReadAndUpdateTheProfile() throws Exception {
        String email = uniqueEmail();
        register(email);

        String token = accessToken(login(email, PASSWORD).andExpect(status().isOk()));

        authorized(get("/api/v1/users/me"), token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.lastLoginAt").isNotEmpty());

        authorized(put("/api/v1/users/me").contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"  Renamed User \"}"), token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Renamed User"));

        User stored = userRepository.findByEmail(email).orElseThrow();
        assertThat(stored.getFullName()).isEqualTo("Renamed User");
        assertThat(stored.getUpdatedBy()).isEqualTo("user:" + stored.getId());
    }

    @Test
    void wrongPasswordAndUnknownEmailGetTheSameAnswer() throws Exception {
        String email = uniqueEmail();
        register(email);

        login(email, "wrong-password-1")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.error.message").value("Invalid email or password."));
        login(uniqueEmail(), PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.error.message").value("Invalid email or password."));
    }

    @Test
    void accountIsLockedAfterFiveWrongPasswords() throws Exception {
        String email = uniqueEmail();
        register(email);

        for (int attempt = 1; attempt <= 5; attempt++) {
            login(email, "wrong-password-1").andExpect(status().isUnauthorized());
        }

        login(email, PASSWORD)
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.error.code").value("ACCOUNT_LOCKED"));
        assertThat(userRepository.findByEmail(email).orElseThrow().getLockedUntil()).isNotNull();
    }

    @Test
    void refreshReplacesTheRefreshTokenAndTheOldOneStopsWorking() throws Exception {
        String firstRefreshToken = refreshToken(register(uniqueEmail()));

        ResultActions refreshed = refresh(firstRefreshToken).andExpect(status().isOk());
        String secondRefreshToken = refreshToken(refreshed);
        String newAccessToken = JsonPath.read(content(refreshed), "$.data.accessToken");

        assertThat(secondRefreshToken).isNotEqualTo(firstRefreshToken);
        authorized(get("/api/v1/users/me"), newAccessToken).andExpect(status().isOk());
        refresh(firstRefreshToken)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("TOKEN_INVALID"));
    }

    @Test
    void reuseOfAnOldRefreshTokenEndsEverySessionOfTheUser() throws Exception {
        String email = uniqueEmail();
        String stolen = refreshToken(register(email));
        String current = refreshToken(refresh(stolen));
        String otherDevice = refreshToken(login(email, PASSWORD));
        // Move the rotation into the past, beyond the grace period for racing requests.
        jdbcTemplate.update("update refresh_tokens set revoked_at = revoked_at - interval '5 minutes' "
                + "where revoked_at is not null and user_id = (select id from users where email = ?)", email);

        refresh(stolen).andExpect(status().isUnauthorized());

        refresh(current).andExpect(status().isUnauthorized());
        refresh(otherDevice).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutEndsTheSessionAndCanBeRepeated() throws Exception {
        String refreshToken = refreshToken(register(uniqueEmail()));

        logout(refreshToken).andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));
        logout(refreshToken).andExpect(status().isOk());

        refresh(refreshToken).andExpect(status().isUnauthorized());
    }

    @Test
    void changingThePasswordEndsAllSessionsAndTheOldPasswordStopsWorking() throws Exception {
        String email = uniqueEmail();
        ResultActions registered = register(email);
        String token = accessToken(registered);
        String refreshToken = refreshToken(registered);

        changePassword(token, "wrong-current-1", "New-passw0rd")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"));
        changePassword(token, PASSWORD, PASSWORD)
                .andExpect(status().isConflict());
        changePassword(token, PASSWORD, "weak")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].field").value("newPassword"));
        changePassword(token, PASSWORD, "New-passw0rd").andExpect(status().isOk());

        refresh(refreshToken).andExpect(status().isUnauthorized());
        login(email, PASSWORD).andExpect(status().isUnauthorized());
        login(email, "New-passw0rd").andExpect(status().isOk());
    }

    @Test
    void administrationIsForbiddenToOrdinaryUsers() throws Exception {
        String token = accessToken(register(uniqueEmail()));

        authorized(get("/api/v1/admin/users"), token)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void administratorListsSearchesAndDisablesUsers() throws Exception {
        String adminToken = adminToken();
        String marker = UUID.randomUUID().toString().substring(0, 8);
        String email = marker + "@example.com";
        ResultActions registered = register(email);
        String userRefreshToken = refreshToken(registered);
        Integer userId = JsonPath.read(content(registered), "$.data.user.id");

        authorized(get("/api/v1/admin/users").param("q", marker.toUpperCase()).param("size", "5"), adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].email").value(email))
                .andExpect(jsonPath("$.meta.totalElements").value(1))
                .andExpect(jsonPath("$.meta.size").value(5))
                .andExpect(jsonPath("$.meta.page").value(0));

        authorized(get("/api/v1/admin/users").param("size", "500"), adminToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details[0].field").value("size"));

        setStatus(adminToken, userId, false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));

        refresh(userRefreshToken).andExpect(status().isUnauthorized());
        login(email, PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCOUNT_DISABLED"));

        setStatus(adminToken, userId, true).andExpect(status().isOk());
        login(email, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void administratorCannotDisableTheirOwnAccountAndGets404ForAnUnknownUser() throws Exception {
        String email = uniqueEmail();
        User admin = authService.createUser(email, PASSWORD, "Admin", List.of(RoleName.USER, RoleName.ADMIN));
        String adminToken = accessToken(login(email, PASSWORD));

        setStatus(adminToken, admin.getId(), false).andExpect(status().isConflict());
        setStatus(adminToken, Long.MAX_VALUE, false)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
    }

    // --- helpers -------------------------------------------------------------------------------

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    private String adminToken() throws Exception {
        String email = uniqueEmail();
        authService.createUser(email, PASSWORD, "Admin", List.of(RoleName.USER, RoleName.ADMIN));
        return accessToken(login(email, PASSWORD));
    }

    private ResultActions register(String email) throws Exception {
        return postJson("/api/v1/auth/register", """
                {"email":"%s","password":"%s","fullName":"Test User"}""".formatted(email, PASSWORD));
    }

    private ResultActions login(String email, String password) throws Exception {
        return postJson("/api/v1/auth/login", """
                {"email":"%s","password":"%s"}""".formatted(email, password));
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return postJson("/api/v1/auth/refresh", "{\"refreshToken\":\"%s\"}".formatted(refreshToken));
    }

    private ResultActions logout(String refreshToken) throws Exception {
        return postJson("/api/v1/auth/logout", "{\"refreshToken\":\"%s\"}".formatted(refreshToken));
    }

    private ResultActions changePassword(String token, String current, String next) throws Exception {
        return authorized(put("/api/v1/users/me/password").contentType(MediaType.APPLICATION_JSON).content("""
                {"currentPassword":"%s","newPassword":"%s"}""".formatted(current, next)), token);
    }

    private ResultActions setStatus(String adminToken, Number userId, boolean enabled) throws Exception {
        return authorized(put("/api/v1/admin/users/" + userId + "/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":" + enabled + "}"), adminToken);
    }

    private ResultActions postJson(String path, String json) throws Exception {
        return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions authorized(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token));
    }

    private static String accessToken(ResultActions result) throws Exception {
        return JsonPath.read(content(result), "$.data.accessToken");
    }

    private static String refreshToken(ResultActions result) throws Exception {
        return JsonPath.read(content(result), "$.data.refreshToken");
    }

    private static String content(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }
}

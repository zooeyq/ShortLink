package com.njust.shortlink;

import com.njust.shortlink.controller.AnalyticsController;
import com.njust.shortlink.controller.AuthController;
import com.njust.shortlink.controller.LinkController;
import com.njust.shortlink.controller.RedirectController;
import com.njust.shortlink.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:analytics;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/test-schema.sql",
        "short-link.cache.enabled=false",
        "short-link.click-buffer.enabled=false",
        "short-link.rate-limit.enabled=false"
})
class AnalyticsAndAliasTests {
    @Autowired LinkController links;
    @Autowired RedirectController redirects;
    @Autowired AnalyticsController analytics;
    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;

    @BeforeEach
    void setup() {
        jdbc.update("DELETE FROM short_link");
        mvc = MockMvcBuilders.standaloneSetup(links, redirects, analytics)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private Long insertLink(long userId, String code, boolean enabled, LocalDateTime expiresAt) {
        jdbc.update("INSERT INTO short_link(user_id,short_code,original_url,enabled,expires_at) VALUES (?,?,?,?,?)",
                userId, code, "https://example.com/" + code, enabled ? 1 : 0, expiresAt);
        return jdbc.queryForObject("SELECT id FROM short_link WHERE short_code = ?", Long.class, code);
    }

    private void insertVisit(Long linkId, LocalDateTime accessedAt) {
        jdbc.update("INSERT INTO link_access_log(link_id, accessed_at, referrer, user_agent) VALUES (?,?,?,?)",
                linkId, accessedAt, "https://example.org/page", "JUnit");
    }

    @Test
    void customAliasIsUsedAndGlobalCollisionReturnsConflict() throws Exception {
        String body = "{\"originalUrl\":\"https://example.com/article\",\"customCode\":\"launch-2026\"}";
        mvc.perform(post("/api/links").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.shortCode").value("launch-2026"))
                .andExpect(jsonPath("$.data.shortUrl").value("http://localhost:8080/s/launch-2026"));

        AuthController.LoginUser other = new AuthController.LoginUser("2", "other", "另一个用户");
        mvc.perform(post("/api/links").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, other).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("该自定义短码已被占用，请换一个"));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM short_link WHERE short_code = 'launch-2026'", Integer.class));

        mvc.perform(get("/s/launch-2026")).andExpect(status().isFound())
                .andExpect(header().string("Location", "https://example.com/article"));
    }

    @Test
    void redirectsAreRecordedAndReturnedInListAndPatchResponses() throws Exception {
        mvc.perform(post("/api/links").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("{\"originalUrl\":\"https://example.com/read\",\"customCode\":\"read-me\"}"))
                .andExpect(status().isOk());
        Long id = jdbc.queryForObject("SELECT id FROM short_link WHERE short_code = 'read-me'", Long.class);

        for (int i = 0; i < 2; i++) {
            mvc.perform(get("/s/read-me").header("Referer", "https://example.org/blog").header("User-Agent", "ShortLinkTest/1.0"))
                    .andExpect(status().isFound());
        }
        mvc.perform(get("/api/links").requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].clickCount").value(2))
                .andExpect(jsonPath("$.data[0].lastAccessedAt").isNotEmpty());

        mvc.perform(patch("/api/links/" + id).contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()).content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.clickCount").value(2))
                .andExpect(jsonPath("$.data.lastAccessedAt").isNotEmpty());
        mvc.perform(get("/s/read-me")).andExpect(status().isForbidden());
        mvc.perform(patch("/api/links/" + id).contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()).content("{\"enabled\":true}"))
                .andExpect(status().isOk());
        mvc.perform(get("/s/read-me")).andExpect(status().isFound());

        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM link_access_log WHERE link_id = ?", Integer.class, id));
        assertEquals("https://example.org/blog", jdbc.queryForObject(
                "SELECT referrer FROM link_access_log WHERE link_id = ? ORDER BY id LIMIT 1", String.class, id));
        assertEquals("ShortLinkTest/1.0", jdbc.queryForObject(
                "SELECT user_agent FROM link_access_log WHERE link_id = ? ORDER BY id LIMIT 1", String.class, id));
    }

    @Test
    void overviewAggregatesOnlyCurrentUsersLinksAndFillsEveryDay() throws Exception {
        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now();
        Long active = insertLink(TestAccount.ID, "active01", true, today.plusDays(20).atTime(23, 0));
        Long disabled = insertLink(TestAccount.ID, "disabled01", false, null);
        Long expired = insertLink(TestAccount.ID, "expired01", true, today.minusDays(1).atTime(23, 0));
        Long foreign = insertLink(2L, "foreign01", true, null);

        insertVisit(active, now);
        insertVisit(active, now);
        insertVisit(active, today.minusDays(1).atTime(12, 0));
        insertVisit(active, today.minusDays(10).atTime(12, 0));
        insertVisit(disabled, now);
        insertVisit(expired, today.minusDays(10).atTime(13, 0));
        insertVisit(foreign, now);

        mvc.perform(get("/api/analytics/overview?days=7")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalLinks").value(3))
                .andExpect(jsonPath("$.data.activeLinks").value(1))
                .andExpect(jsonPath("$.data.totalClicks").value(6))
                .andExpect(jsonPath("$.data.clicksInRange").value(4))
                .andExpect(jsonPath("$.data.daily.length()").value(7))
                .andExpect(jsonPath("$.data.daily[0].clicks").value(0))
                .andExpect(jsonPath("$.data.daily[5].clicks").value(1))
                .andExpect(jsonPath("$.data.daily[6].date").value(today.toString()))
                .andExpect(jsonPath("$.data.daily[6].clicks").value(3));

        mvc.perform(get("/api/analytics/overview?days=30")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.daily.length()").value(30))
                .andExpect(jsonPath("$.data.clicksInRange").value(6));

        AuthController.LoginUser other = new AuthController.LoginUser("2", "other", "另一个用户");
        mvc.perform(get("/api/analytics/overview?days=7")
                        .requestAttr(AuthController.SESSION_USER, other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalLinks").value(1))
                .andExpect(jsonPath("$.data.totalClicks").value(1))
                .andExpect(jsonPath("$.data.clicksInRange").value(1));
    }

    @Test
    void perLinkAnalyticsChecksOwnershipAndBounds() throws Exception {
        LocalDate today = LocalDate.now();
        Long mine = insertLink(TestAccount.ID, "mine0001", true, null);
        Long foreign = insertLink(2L, "other001", true, null);
        insertVisit(mine, LocalDateTime.now());
        insertVisit(mine, today.minusDays(2).atTime(12, 0));
        insertVisit(mine, today.minusDays(20).atTime(12, 0));
        insertVisit(foreign, LocalDateTime.now());

        mvc.perform(get("/api/analytics/links/" + mine + "?days=7")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.linkId").value(mine))
                .andExpect(jsonPath("$.data.totalClicks").value(3))
                .andExpect(jsonPath("$.data.clicksInRange").value(2))
                .andExpect(jsonPath("$.data.daily.length()").value(7))
                .andExpect(jsonPath("$.data.daily[6].clicks").value(1));

        mvc.perform(get("/api/analytics/links/" + foreign + "?days=7")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.msg").value("短链接不存在"));
        mvc.perform(get("/api/analytics/links/999999?days=7")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isNotFound());
        for (String days : new String[]{"0", "91", "999"}) {
            mvc.perform(get("/api/analytics/overview?days=" + days)
                            .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.msg").value("统计天数需在 1–90 之间"));
        }
        mvc.perform(get("/api/analytics/links/abc?days=7")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/analytics/links/0?days=7")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deletingLinkIsOwnerScopedAndKeepsRecordsForRecycleBin() throws Exception {
        Long id = insertLink(TestAccount.ID, "delete-me", true, null);
        insertVisit(id, LocalDateTime.now());
        insertVisit(id, LocalDateTime.now());
        AuthController.LoginUser other = new AuthController.LoginUser("2", "other", "另一个用户");

        mvc.perform(delete("/api/links/" + id).requestAttr(AuthController.SESSION_USER, other))
                .andExpect(status().isNotFound());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM short_link WHERE id = ?", Integer.class, id));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM link_access_log WHERE link_id = ?", Integer.class, id));

        mvc.perform(delete("/api/links/" + id).requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM short_link WHERE id = ? AND deleted_at IS NOT NULL", Integer.class, id));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM link_access_log WHERE link_id = ?", Integer.class, id));
        mvc.perform(get("/s/delete-me")).andExpect(status().isNotFound());
        mvc.perform(get("/api/analytics/links/" + id + "?days=7")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isNotFound());

        mvc.perform(delete("/api/links/" + id).requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isNotFound());
        for (String invalidId : new String[]{"0", "-1", "abc"}) {
            mvc.perform(delete("/api/links/" + invalidId)
                            .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                    .andExpect(status().isBadRequest());
        }
    }
}

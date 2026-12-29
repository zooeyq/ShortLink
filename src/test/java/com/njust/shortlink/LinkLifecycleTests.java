package com.njust.shortlink;

import com.njust.shortlink.controller.LinkController;
import com.njust.shortlink.controller.RedirectController;
import com.njust.shortlink.controller.AuthController;
import com.njust.shortlink.exception.GlobalExceptionHandler;
import com.njust.shortlink.mapper.LinkMapper;
import com.njust.shortlink.pojo.ShortLink;
import com.njust.shortlink.service.LinkService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:lifecycle;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/test-schema.sql",
        "short-link.cache.enabled=false",
        "short-link.click-buffer.enabled=false",
        "short-link.rate-limit.enabled=false"
})
class LinkLifecycleTests {
    @Autowired LinkController links;
    @Autowired RedirectController redirects;
    @Autowired JdbcTemplate jdbc;
    @Autowired LinkService service;
    @Autowired LinkMapper mapper;
    MockMvc mvc;

    @BeforeEach
    void setup() {
        jdbc.update("DELETE FROM short_link");
        mvc = MockMvcBuilders.standaloneSetup(links, redirects)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void createListDisableEnableAndRedirectUsingRealMapper() throws Exception {
        mvc.perform(post("/api/links").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("{\"originalUrl\":\"https://example.com\",\"expiresAt\":\"2099-01-01 00:00:00\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").isNumber());
        var link = service.listShortLinks(TestAccount.ID).get(0);
        assertEquals(TestAccount.ID, link.getUserId());
        mvc.perform(get("/api/links")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(jsonPath("$.data[0].expiresAt").value("2099-01-01 00:00:00"))
                .andExpect(jsonPath("$.data[0].shortUrl")
                        .value("http://localhost:8080/s/" + link.getShortCode()));
        mvc.perform(get("/s/" + link.getShortCode()))
                .andExpect(status().isFound()).andExpect(header().string("Location", "https://example.com"))
                .andExpect(header().string("Cache-Control", "no-store")).andExpect(content().string(""));
        for (boolean enabled : new boolean[]{false, false, true, true}) {
            mvc.perform(patch("/api/links/" + link.getId()).contentType(MediaType.APPLICATION_JSON)
                            .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                            .content("{\"enabled\":" + enabled + "}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.enabled").value(enabled))
                    .andExpect(jsonPath("$.data.originalUrl").value("https://example.com"))
                    .andExpect(jsonPath("$.data.expiresAt").value("2099-01-01 00:00:00"))
                    .andExpect(jsonPath("$.data.shortUrl")
                            .value("http://localhost:8080/s/" + link.getShortCode()));
            mvc.perform(get("/api/links")
                            .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                    .andExpect(jsonPath("$.data[0].enabled").value(enabled));
            mvc.perform(get("/s/" + link.getShortCode()))
                    .andExpect(status().is(enabled ? 302 : 403));
        }
    }

    @Test
    void creatorIdIsPersistedAndReturnedByAllQueries() throws Exception {
        ShortLink link = new ShortLink();
        link.setUserId(TestAccount.ID);
        link.setShortCode("owner01");
        link.setOriginalUrl("https://example.com");
        link.setEnabled(true);
        mapper.insert(link);

        assertEquals(TestAccount.ID, mapper.selectById(link.getId(), TestAccount.ID).getUserId());
        assertEquals(TestAccount.ID, mapper.selectByShortCode(link.getShortCode()).getUserId());
        assertEquals(TestAccount.ID, mapper.selectAll(TestAccount.ID).get(0).getUserId());
        mvc.perform(get("/api/links")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(jsonPath("$.data[0].userId").value(TestAccount.ID))
                .andExpect(jsonPath("$.data[0].shortUrl").value("http://localhost:8080/s/owner01"));
        mvc.perform(patch("/api/links/" + link.getId()).contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(TestAccount.ID))
                .andExpect(jsonPath("$.data.shortUrl").value("http://localhost:8080/s/owner01"));
        assertEquals(TestAccount.ID, mapper.selectById(link.getId(), TestAccount.ID).getUserId());
    }

    @Test
    void ownerCanEditAndClearRemarkWhileOtherUsersAndRedirectCannotReadIt() throws Exception {
        mvc.perform(post("/api/links").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("{\"originalUrl\":\"https://example.com\",\"remark\":\"  公众号推广  \"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.remark").value("公众号推广"));
        ShortLink link = service.listShortLinks(TestAccount.ID).get(0);
        assertEquals("公众号推广", link.getRemark());
        String path = "/api/links/" + link.getId() + "/remark";
        var other = new AuthController.LoginUser("2", "other", "另一个用户");
        mvc.perform(patch(path).contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, other).content("{\"remark\":null}"))
                .andExpect(status().isNotFound());
        for (String invalid : new String[]{"{}", "{\"remark\":1}", "{\"remark\":\"" + "汉".repeat(101) + "\"}"}) {
            mvc.perform(patch(path).contentType(MediaType.APPLICATION_JSON)
                            .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()).content(invalid))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/s/" + link.getShortCode()))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://example.com"))
                .andExpect(content().string(""));
        String boundary = "汉".repeat(100);
        mvc.perform(patch(path).contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("{\"remark\":\"" + boundary + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.remark").value(boundary))
                .andExpect(jsonPath("$.data.clickCount").value(1));
        mvc.perform(patch(path).contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()).content("{\"remark\":null}"))
                .andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertNull(service.listShortLinks(TestAccount.ID).get(0).getRemark());
    }

    @Test
    void databaseRejectsLinksWithoutCreator() {
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update("INSERT INTO short_link(short_code,original_url,enabled) VALUES ('noowner','https://example.com',1)"));
    }

    @Test
    void enablingExpiredLinkDoesNotRenewIt() throws Exception {
        jdbc.update("INSERT INTO short_link(user_id,short_code,original_url,enabled,expires_at) VALUES (1,'expired','https://example.com',0,'2000-01-01 00:00:00')");
        var link = service.listShortLinks(TestAccount.ID).get(0);
        mvc.perform(get("/s/expired")).andExpect(status().isForbidden());
        mvc.perform(patch("/api/links/" + link.getId()).contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.expiresAt").value("2000-01-01 00:00:00"));
        mvc.perform(get("/s/expired")).andExpect(status().isGone());
    }

    @Test
    void invalidUpdatesDoNotChangeDatabaseAndMissingIdReturns404() throws Exception {
        jdbc.update("INSERT INTO short_link(user_id,short_code,original_url,enabled) VALUES (1,'abc1234','https://example.com',1)");
        var link = service.listShortLinks(TestAccount.ID).get(0);
        for (String body : new String[]{"{}", "{\"enabled\":null}", "{", "", "{\"enabled\":{}}"}) {
            mvc.perform(patch("/api/links/" + link.getId()).contentType(MediaType.APPLICATION_JSON)
                            .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                            .content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(0));
        }
        for (String id : new String[]{"0", "-1", "abc", "9999999999999999999999999"}) {
            mvc.perform(patch("/api/links/" + id).contentType(MediaType.APPLICATION_JSON)
                            .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                            .content("{\"enabled\":false}"))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(patch("/api/links/9223372036854775807").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("{\"enabled\":false}")).andExpect(status().isNotFound());
        mvc.perform(patch("/api/links/" + link.getId()).contentType(MediaType.TEXT_PLAIN)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("false")).andExpect(status().isUnsupportedMediaType());
        mvc.perform(get("/api/links")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(jsonPath("$.data[0].enabled").value(true));
    }

    @Test
    void listsOnlyLinksOwnedByCurrentUser() throws Exception {
        jdbc.update("INSERT INTO short_link(user_id,short_code,original_url,enabled) VALUES (?,?,?,1)",
                TestAccount.ID, "mine001", "https://example.com/mine");
        jdbc.update("INSERT INTO short_link(user_id,short_code,original_url,enabled) VALUES (?,?,?,1)",
                2L, "other01", "https://example.com/other");

        AuthController.LoginUser other = new AuthController.LoginUser("2", "other", "另一个用户");
        mvc.perform(get("/api/links")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].shortCode").value("mine001"))
                .andExpect(jsonPath("$.data[0].userId").value(TestAccount.ID))
                .andExpect(jsonPath("$.data[0].shortUrl").value("http://localhost:8080/s/mine001"));
        mvc.perform(get("/api/links")
                        .requestAttr(AuthController.SESSION_USER, other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].shortCode").value("other01"))
                .andExpect(jsonPath("$.data[0].userId").value(2))
                .andExpect(jsonPath("$.data[0].shortUrl").value("http://localhost:8080/s/other01"));
    }

    @Test
    void cannotUpdateAnotherUsersLinkAndRepeatDisableIsIdempotent() throws Exception {
        jdbc.update("INSERT INTO short_link(user_id,short_code,original_url,enabled) VALUES (?,?,?,1)",
                2L, "other01", "https://example.com/other");
        Long otherLinkId = jdbc.queryForObject(
                "SELECT id FROM short_link WHERE short_code = 'other01'", Long.class);
        AuthController.LoginUser other = new AuthController.LoginUser("2", "other", "另一个用户");

        mvc.perform(patch("/api/links/" + otherLinkId).contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("{\"enabled\":false}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/s/other01")).andExpect(status().isFound());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM short_link WHERE id = ? AND enabled = 1", Integer.class, otherLinkId));

        for (boolean enabled : new boolean[]{false, false, true}) {
            mvc.perform(patch("/api/links/" + otherLinkId).contentType(MediaType.APPLICATION_JSON)
                            .requestAttr(AuthController.SESSION_USER, other)
                            .content("{\"enabled\":" + enabled + "}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.id").value(otherLinkId))
                    .andExpect(jsonPath("$.data.enabled").value(enabled))
                    .andExpect(jsonPath("$.data.shortUrl").value("http://localhost:8080/s/other01"));
            mvc.perform(get("/s/other01")).andExpect(status().is(enabled ? 302 : 403));
        }
    }
}

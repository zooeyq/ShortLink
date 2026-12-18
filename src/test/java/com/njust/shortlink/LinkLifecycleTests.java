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
        "spring.sql.init.schema-locations=classpath:db/test-schema.sql"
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
        var link = service.listShortLinks().get(0);
        assertEquals(TestAccount.ID, link.getUserId());
        mvc.perform(get("/api/links"))
                .andExpect(jsonPath("$.data[0].expiresAt").value("2099-01-01 00:00:00"));
        mvc.perform(get("/s/" + link.getShortCode()))
                .andExpect(status().isFound()).andExpect(header().string("Location", "https://example.com"))
                .andExpect(header().string("Cache-Control", "no-store")).andExpect(content().string(""));
        for (boolean enabled : new boolean[]{false, false, true, true}) {
            mvc.perform(patch("/api/links/" + link.getId()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"enabled\":" + enabled + "}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.enabled").value(enabled))
                    .andExpect(jsonPath("$.data.originalUrl").value("https://example.com"))
                    .andExpect(jsonPath("$.data.expiresAt").value("2099-01-01 00:00:00"));
            mvc.perform(get("/api/links")).andExpect(jsonPath("$.data[0].enabled").value(enabled));
            mvc.perform(get("/s/" + link.getShortCode()))
                    .andExpect(status().is(enabled ? 302 : 403));
        }
    }

    @Test
    void creatorIdIsPersistedAndReturnedByAllQueries() throws Exception {
        ShortLink link = new ShortLink();
        link.setUserId(42L);
        link.setShortCode("owner42");
        link.setOriginalUrl("https://example.com");
        link.setEnabled(true);
        mapper.insert(link);

        assertEquals(42L, mapper.selectById(link.getId()).getUserId());
        assertEquals(42L, mapper.selectByShortCode(link.getShortCode()).getUserId());
        assertEquals(42L, mapper.selectAll().get(0).getUserId());
        mvc.perform(get("/api/links"))
                .andExpect(jsonPath("$.data[0].userId").value(42));
        mvc.perform(patch("/api/links/" + link.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(42));
        assertEquals(42L, mapper.selectById(link.getId()).getUserId());
    }

    @Test
    void databaseRejectsLinksWithoutCreator() {
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update("INSERT INTO short_link(short_code,original_url,enabled) VALUES ('noowner','https://example.com',1)"));
    }

    @Test
    void enablingExpiredLinkDoesNotRenewIt() throws Exception {
        jdbc.update("INSERT INTO short_link(user_id,short_code,original_url,enabled,expires_at) VALUES (1,'expired','https://example.com',0,'2000-01-01 00:00:00')");
        var link = service.listShortLinks().get(0);
        mvc.perform(get("/s/expired")).andExpect(status().isForbidden());
        mvc.perform(patch("/api/links/" + link.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.expiresAt").value("2000-01-01 00:00:00"));
        mvc.perform(get("/s/expired")).andExpect(status().isGone());
    }

    @Test
    void invalidUpdatesDoNotChangeDatabaseAndMissingIdReturns404() throws Exception {
        jdbc.update("INSERT INTO short_link(user_id,short_code,original_url,enabled) VALUES (1,'abc1234','https://example.com',1)");
        var link = service.listShortLinks().get(0);
        for (String body : new String[]{"{}", "{\"enabled\":null}", "{", "", "{\"enabled\":{}}"}) {
            mvc.perform(patch("/api/links/" + link.getId()).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(0));
        }
        for (String id : new String[]{"0", "-1", "abc", "9999999999999999999999999"}) {
            mvc.perform(patch("/api/links/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(patch("/api/links/9223372036854775807").contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":false}")).andExpect(status().isNotFound());
        mvc.perform(patch("/api/links/" + link.getId()).contentType(MediaType.TEXT_PLAIN)
                .content("false")).andExpect(status().isUnsupportedMediaType());
        mvc.perform(get("/api/links")).andExpect(jsonPath("$.data[0].enabled").value(true));
    }
}

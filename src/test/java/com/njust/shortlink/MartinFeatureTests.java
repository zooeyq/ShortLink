package com.njust.shortlink;

import com.jayway.jsonpath.JsonPath;
import com.njust.shortlink.controller.AnalyticsController;
import com.njust.shortlink.controller.AuthController;
import com.njust.shortlink.controller.GroupController;
import com.njust.shortlink.controller.LinkController;
import com.njust.shortlink.controller.RecycleBinController;
import com.njust.shortlink.controller.RedirectController;
import com.njust.shortlink.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:martin;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/test-schema.sql",
        "short-link.cache.enabled=false",
        "short-link.click-buffer.enabled=false",
        "short-link.rate-limit.enabled=false"
})
class MartinFeatureTests {
    private static final String CHROME = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final String IPHONE = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) "
            + "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1";

    @Autowired LinkController links;
    @Autowired RedirectController redirects;
    @Autowired AnalyticsController analytics;
    @Autowired GroupController groups;
    @Autowired RecycleBinController recycleBin;
    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;

    @BeforeEach
    void setup() {
        jdbc.update("DELETE FROM link_access_log");
        jdbc.update("DELETE FROM short_link");
        jdbc.update("DELETE FROM link_group");
        mvc = MockMvcBuilders.standaloneSetup(links, redirects, analytics, groups, recycleBin)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private long number(MvcResult result, String path) throws Exception {
        Number value = JsonPath.read(result.getResponse().getContentAsString(), path);
        return value.longValue();
    }

    private MvcResult create(String code, Long groupId) throws Exception {
        String group = groupId == null ? "" : ",\"groupId\":" + groupId;
        return mvc.perform(post("/api/links").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("{\"originalUrl\":\"https://example.com/" + code + "\",\"customCode\":\""
                                + code + "\"" + group + "}"))
                .andExpect(status().isOk()).andReturn();
    }

    @Test
    void groupsAreOwnedOrderedCountedAndCleanupLinksOnDelete() throws Exception {
        MvcResult first = mvc.perform(post("/api/groups").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()).content("{\"name\":\" 工作 \"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.name").value("工作"))
                .andExpect(jsonPath("$.data.linkCount").value(0)).andReturn();
        long g1 = number(first, "$.data.id");
        MvcResult second = mvc.perform(post("/api/groups").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()).content("{\"name\":\"学习\"}"))
                .andExpect(status().isOk()).andReturn();
        long g2 = number(second, "$.data.id");

        mvc.perform(post("/api/groups").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()).content("{\"name\":\"工作\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/groups").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()).content("{\"name\":\"  \"}"))
                .andExpect(status().isBadRequest());

        long linkId = number(create("group-link", g1), "$.data.id");
        mvc.perform(get("/api/groups").requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(g1))
                .andExpect(jsonPath("$.data[0].linkCount").value(1))
                .andExpect(jsonPath("$.data[1].linkCount").value(0));
        mvc.perform(patch("/api/groups/" + g1).contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()).content("{\"name\":\"项目\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.name").value("项目"))
                .andExpect(jsonPath("$.data.linkCount").value(1));
        create("group-link-2", g1);

        mvc.perform(put("/api/groups/order").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("{\"groupIds\":[" + g2 + "," + g1 + "]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].id").value(g2))
                .andExpect(jsonPath("$.data[1].id").value(g1));
        mvc.perform(put("/api/groups/order").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("{\"groupIds\":[" + g2 + "]}"))
                .andExpect(status().isBadRequest());

        mvc.perform(patch("/api/links/" + linkId + "/group").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("{\"groupId\":" + g2 + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.groupId").value(g2))
                .andExpect(jsonPath("$.data.groupName").value("学习"));
        mvc.perform(patch("/api/links/" + linkId + "/group").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()).content("{\"groupId\":null}"))
                .andExpect(status().isOk());
        assertNull(jdbc.queryForObject("SELECT group_id FROM short_link WHERE id=?", Long.class, linkId));

        AuthController.LoginUser other = new AuthController.LoginUser("2", "other", "另一个用户");
        mvc.perform(patch("/api/groups/" + g2).contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, other).content("{\"name\":\"越权\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/groups/" + g1).requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk());
        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM short_link WHERE group_id IS NULL AND short_code LIKE 'group-link%'", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM link_group WHERE id=?", Integer.class, g1));
        mvc.perform(post("/api/links").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("{\"originalUrl\":\"https://example.com\",\"groupId\":" + g1 + "}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void batchIsAtomicAndRecycleBinSupportsRestorePurgeAndOwnership() throws Exception {
        mvc.perform(post("/api/links/batch").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("{\"links\":[{\"originalUrl\":\"https://example.com/a\",\"customCode\":\"batch-a1\"},"
                                + "{\"originalUrl\":\"https://example.com/b\",\"customCode\":\"batch-b1\"}]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.createdCount").value(2))
                .andExpect(jsonPath("$.data.links[0].shortCode").value("batch-a1"))
                .andExpect(jsonPath("$.data.links[1].shortCode").value("batch-b1"));
        mvc.perform(post("/api/links/batch").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("{\"links\":[{\"originalUrl\":\"https://example.com/c\",\"customCode\":\"batch-c1\"},"
                                + "{\"originalUrl\":\"https://example.com/dup\",\"customCode\":\"batch-a1\"}]}"))
                .andExpect(status().isConflict());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM short_link", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM short_link WHERE short_code='batch-c1'", Integer.class));
        mvc.perform(post("/api/links/batch").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()).content("{\"links\":[]}"))
                .andExpect(status().isBadRequest());

        long id = jdbc.queryForObject("SELECT id FROM short_link WHERE short_code='batch-a1'", Long.class);
        mvc.perform(patch("/api/links/" + id + "/remark").contentType(MediaType.APPLICATION_JSON)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                        .content("{\"remark\":\"Quarterly campaign\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/s/batch-a1").header("User-Agent", CHROME)).andExpect(status().isFound());
        mvc.perform(delete("/api/links/" + id).requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk());
        mvc.perform(get("/s/batch-a1")).andExpect(status().isNotFound());
        mvc.perform(get("/api/analytics/links/" + id + "?days=7")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())).andExpect(status().isNotFound());
        mvc.perform(get("/api/recycle-bin").param("keyword", "CAMPAIGN")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].remark").value("Quarterly campaign"))
                .andExpect(jsonPath("$.data[0].shortCode").value("batch-a1"))
                .andExpect(jsonPath("$.data[0].deletedAt").isNotEmpty())
                .andExpect(jsonPath("$.data[0].clickCount").value(1));
        AuthController.LoginUser other = new AuthController.LoginUser("2", "other", "另一个用户");
        mvc.perform(get("/api/recycle-bin").requestAttr(AuthController.SESSION_USER, other))
                .andExpect(jsonPath("$.data", hasSize(0)));
        mvc.perform(post("/api/recycle-bin/" + id + "/restore").requestAttr(AuthController.SESSION_USER, other))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/recycle-bin/" + id).requestAttr(AuthController.SESSION_USER, other))
                .andExpect(status().isNotFound());

        mvc.perform(post("/api/recycle-bin/" + id + "/restore")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.shortCode").value("batch-a1"))
                .andExpect(jsonPath("$.data.remark").value("Quarterly campaign"));
        mvc.perform(get("/s/batch-a1").header("User-Agent", CHROME)).andExpect(status().isFound());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM link_access_log WHERE link_id=?", Integer.class, id));

        mvc.perform(delete("/api/links/" + id).requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/recycle-bin/" + id).requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM short_link WHERE id=?", Integer.class, id));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM link_access_log WHERE link_id=?", Integer.class, id));
        mvc.perform(post("/api/recycle-bin/" + id + "/restore").requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isNotFound());

        long second = jdbc.queryForObject("SELECT id FROM short_link WHERE short_code='batch-b1'", Long.class);
        mvc.perform(delete("/api/links/" + second).requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/recycle-bin?keyword=batch").requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(jsonPath("$.data", hasSize(1)));
        mvc.perform(delete("/api/recycle-bin").requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(1));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM short_link", Integer.class));
    }

    @Test
    void insightsAggregateParsedVisitsAndRespectLinkOwnership() throws Exception {
        long first = number(create("insight-a", null), "$.data.id");
        create("insight-b", null);
        for (int i = 0; i < 2; i++) {
            mvc.perform(get("/s/insight-a").header("User-Agent", CHROME)
                            .header("Referer", "https://github.com/acme/repo")).andExpect(status().isFound());
        }
        mvc.perform(get("/s/insight-a").header("User-Agent", IPHONE)).andExpect(status().isFound());
        mvc.perform(get("/s/insight-b").header("User-Agent", CHROME)
                        .header("Referer", "https://github.com/acme/repo")).andExpect(status().isFound());

        mvc.perform(get("/api/analytics/insights?days=7")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.clicksInRange").value(4))
                .andExpect(jsonPath("$.data.uniqueVisitors").value(2))
                .andExpect(jsonPath("$.data.browsers[0].label").value("Chrome"))
                .andExpect(jsonPath("$.data.browsers[0].clicks").value(3))
                .andExpect(jsonPath("$.data.browsers[1].label").value("Safari"))
                .andExpect(jsonPath("$.data.operatingSystems[0].label").value("Windows"))
                .andExpect(jsonPath("$.data.operatingSystems[1].label").value("iOS"))
                .andExpect(jsonPath("$.data.devices[0].label").value("桌面"))
                .andExpect(jsonPath("$.data.devices[1].label").value("手机"))
                .andExpect(jsonPath("$.data.sources[0].label").value("github.com"))
                .andExpect(jsonPath("$.data.sources[0].clicks").value(3))
                .andExpect(jsonPath("$.data.sources[1].label").value("直接访问"))
                .andExpect(jsonPath("$.data.recentVisits", hasSize(4)))
                .andExpect(jsonPath("$.data.recentVisits[0].browser").value("Chrome"))
                .andExpect(jsonPath("$.data.recentVisits[0].shortUrl").value("http://localhost:8080/s/insight-b"))
                .andExpect(jsonPath("$.data.recentVisits[0].accessedAt").isNotEmpty());
        mvc.perform(get("/api/analytics/insights?days=7&linkId=" + first)
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.clicksInRange").value(3))
                .andExpect(jsonPath("$.data.uniqueVisitors").value(2))
                .andExpect(jsonPath("$.data.browsers", hasSize(2)))
                .andExpect(jsonPath("$.data.devices[0].label").value("桌面"))
                .andExpect(jsonPath("$.data.recentVisits[0].browser").value("Safari"));

        AuthController.LoginUser other = new AuthController.LoginUser("2", "other", "另一个用户");
        mvc.perform(get("/api/analytics/insights?days=7").requestAttr(AuthController.SESSION_USER, other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.clicksInRange").value(0))
                .andExpect(jsonPath("$.data.uniqueVisitors").value(0))
                .andExpect(jsonPath("$.data.browsers", hasSize(0)));
        mvc.perform(get("/api/analytics/insights?days=7&linkId=" + first).requestAttr(AuthController.SESSION_USER, other))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.msg").value("短链接不存在"));
        mvc.perform(get("/api/analytics/insights?days=7&linkId=0")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/analytics/insights?days=91")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isBadRequest());
        String hash = jdbc.queryForObject("SELECT visitor_hash FROM link_access_log LIMIT 1", String.class);
        assertNotNull(hash);
        assertEquals(64, hash.length());
    }
}

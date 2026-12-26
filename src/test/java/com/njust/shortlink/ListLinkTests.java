package com.njust.shortlink;

import com.njust.shortlink.controller.LinkController;
import com.njust.shortlink.controller.AuthController;
import com.njust.shortlink.exception.GlobalExceptionHandler;
import com.njust.shortlink.mapper.LinkMapper;
import com.njust.shortlink.pojo.ShortLink;
import com.njust.shortlink.service.impl.LinkServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ListLinkTests {
    private LinkMapper listMapper(List<ShortLink> links) {
        return new LinkMapper() {
            @Override
            public ShortLink selectById(Long id, Long userId) {
                throw new UnsupportedOperationException("Not expected");
            }

            @Override
            public int updateEnabled(Long id, boolean enabled, Long userId) {
                throw new UnsupportedOperationException("Not expected");
            }

            @Override
            public int insert(ShortLink link) {
                throw new UnsupportedOperationException("Listing must not insert records");
            }

            @Override
            public ShortLink selectByShortCode(String code) {
                throw new UnsupportedOperationException("Listing must not query a single record");
            }

            @Override
            public List<ShortLink> selectAll(Long userId) {
                assertEquals(TestAccount.ID, userId);
                return links;
            }

            @Override
            public int deleteById(Long id, Long userId) {
                throw new UnsupportedOperationException("Not expected");
            }
        };
    }

    private MockMvc mvc(LinkMapper mapper) {
        LinkServiceImpl service = new LinkServiceImpl();
        ReflectionTestUtils.setField(service, "linkMapper", mapper);
        ReflectionTestUtils.setField(service, "baseUrl", "http://localhost:8080");
        LinkController controller = new LinkController();
        ReflectionTestUtils.setField(controller, "linkService", service);
        return MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void returnsEmptyArrayWhenThereAreNoLinks() throws Exception {
        LinkMapper mapper = listMapper(List.of());

        mvc(mapper).perform(get("/api/links")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data").isEmpty());

    }

    @Test
    void includesDisabledAndExpiredLinksWithTimestamps() throws Exception {
        ShortLink link = new ShortLink();
        link.setId(2L);
        link.setShortCode("aB3x9Qk");
        link.setOriginalUrl("https://example.com");
        link.setEnabled(false);
        link.setExpiresAt(LocalDateTime.of(2000, 1, 2, 0, 0));
        link.setCreatedAt(LocalDateTime.of(2000, 1, 1, 0, 0));
        link.setUpdatedAt(LocalDateTime.of(2000, 1, 2, 0, 0));
        LinkMapper mapper = listMapper(List.of(link));

        mvc(mapper).perform(get("/api/links")
                        .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(2))
                .andExpect(jsonPath("$.data[0].shortCode").value("aB3x9Qk"))
                .andExpect(jsonPath("$.data[0].shortUrl").value("http://localhost:8080/s/aB3x9Qk"))
                .andExpect(jsonPath("$.data[0].originalUrl").value("https://example.com"))
                .andExpect(jsonPath("$.data[0].enabled").value(false))
                .andExpect(jsonPath("$.data[0].expiresAt").isNotEmpty())
                .andExpect(jsonPath("$.data[0].createdAt").isNotEmpty())
                .andExpect(jsonPath("$.data[0].updatedAt").isNotEmpty());

    }
}

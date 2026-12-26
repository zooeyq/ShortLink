package com.njust.shortlink;

import com.njust.shortlink.controller.AuthController;
import com.njust.shortlink.controller.LinkController;
import com.njust.shortlink.exception.GlobalExceptionHandler;
import com.njust.shortlink.mapper.LinkMapper;
import com.njust.shortlink.pojo.ShortLink;
import com.njust.shortlink.dto.CreateLinkRequest;
import com.njust.shortlink.dto.CreateLinkResponse;
import com.njust.shortlink.service.LinkService;
import com.njust.shortlink.service.impl.LinkServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CreateLinkTests {
    private LinkMapper insertMapper(java.util.function.ToIntFunction<ShortLink> insert) {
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
                return insert.applyAsInt(link);
            }

            @Override
            public ShortLink selectByShortCode(String code) {
                throw new UnsupportedOperationException("Query is not expected in create tests");
            }

            @Override
            public java.util.List<ShortLink> selectAll(Long userId) {
                throw new UnsupportedOperationException("Listing is not expected in create tests");
            }

            @Override
            public int deleteById(Long id, Long userId) {
                throw new UnsupportedOperationException("Deleting is not expected in create tests");
            }
        };
    }

    private MockMvc mvc() {
        LinkController controller = new LinkController();
        LinkService service = new LinkServiceImpl() {
            @Override
            public CreateLinkResponse createLink(CreateLinkRequest request, Long userId) {
                assertEquals(TestAccount.ID, userId);
                CreateLinkResponse response = new CreateLinkResponse();
                response.setShortUrl("http://localhost:8080/s/abc1234");
                return response;
            }
        };
        ReflectionTestUtils.setField(controller, "linkService", service);
        return MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void acceptsJsonAndReturnsResult() throws Exception {
        mvc().perform(post("/api/links").contentType(MediaType.APPLICATION_JSON)
                .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                .content("{\"originalUrl\":\"https://example.com\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.shortUrl").value("http://localhost:8080/s/abc1234"));
    }

    @Test
    void rejectsInvalidInputWithUnifiedBadRequest() throws Exception {
        for (String body : new String[]{
                "{}", "{\"originalUrl\":\"   \"}",
                "{\"originalUrl\":\"ftp://example.com\"}",
                "{\"originalUrl\":\"https://example.com\",\"customCode\":\"ab\"}",
                "{\"originalUrl\":\"https://example.com\",\"customCode\":\"12345678901234567\"}",
                "{\"originalUrl\":\"https://example.com\",\"customCode\":\"bad code!\"}",
                "{\"originalUrl\":\"https://example.com\",\"expiresAt\":\"2000-01-01 00:00:00\"}",
                "{\"originalUrl\":\"https://example.com\",\"expiresAt\":\"invalid\"}", "{"}) {
            mvc().perform(post("/api/links").contentType(MediaType.APPLICATION_JSON)
                            .requestAttr(AuthController.SESSION_USER, TestAccount.loginUser())
                            .content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(0));
        }
    }

    @Test
    void returnsCodeThatWasActuallySavedAfterCollision() {
        LinkServiceImpl service = new LinkServiceImpl();
        AtomicInteger attempts = new AtomicInteger();
        AtomicReference<String> savedCode = new AtomicReference<>();
        LinkMapper mapper = insertMapper(link -> {
            assertEquals(TestAccount.ID, link.getUserId());
            if (attempts.incrementAndGet() == 1) {
                throw new DuplicateKeyException("collision");
            }
            savedCode.set(link.getShortCode());
            return 1;
        });
        ReflectionTestUtils.setField(service, "linkMapper", mapper);
        ReflectionTestUtils.setField(service, "baseUrl", "http://localhost:8080/");
        CreateLinkRequest request = new CreateLinkRequest();
        request.setOriginalUrl("https://example.com");
        CreateLinkResponse response = service.createLink(request, TestAccount.ID);
        assertEquals(2, attempts.get());
        assertEquals(savedCode.get(), response.getShortCode());
        assertEquals("http://localhost:8080/s/" + savedCode.get(), response.getShortUrl());
    }

    @Test
    void stopsAfterFiveCollisions() {
        LinkServiceImpl service = new LinkServiceImpl();
        AtomicInteger attempts = new AtomicInteger();
        LinkMapper mapper = insertMapper(link -> {
            attempts.incrementAndGet();
            throw new DuplicateKeyException("collision");
        });
        ReflectionTestUtils.setField(service, "linkMapper", mapper);
        ReflectionTestUtils.setField(service, "baseUrl", "http://localhost:8080");
        CreateLinkRequest request = new CreateLinkRequest();
        request.setOriginalUrl("https://example.com");
        assertThrows(DuplicateKeyException.class, () -> service.createLink(request, TestAccount.ID));
        assertEquals(5, attempts.get());
    }

    @Test
    void customCodeCollisionReturnsConflictWithoutRetry() {
        LinkServiceImpl service = new LinkServiceImpl();
        AtomicInteger attempts = new AtomicInteger();
        LinkMapper mapper = insertMapper(link -> {
            attempts.incrementAndGet();
            throw new DuplicateKeyException("code already used");
        });
        ReflectionTestUtils.setField(service, "linkMapper", mapper);
        ReflectionTestUtils.setField(service, "baseUrl", "http://localhost:8080");
        CreateLinkRequest request = new CreateLinkRequest();
        request.setOriginalUrl("https://example.com");
        request.setCustomCode("launch-2026");

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.createLink(request, TestAccount.ID));
        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        assertEquals("该自定义短码已被占用，请换一个", exception.getReason());
        assertEquals(1, attempts.get());
    }

    @Test
    void persistedCustomCodeIsReturnedInsteadOfGeneratedCode() {
        LinkServiceImpl service = new LinkServiceImpl();
        AtomicReference<String> savedCode = new AtomicReference<>();
        LinkMapper mapper = insertMapper(link -> {
            savedCode.set(link.getShortCode());
            link.setId(9L);
            return 1;
        });
        ReflectionTestUtils.setField(service, "linkMapper", mapper);
        ReflectionTestUtils.setField(service, "baseUrl", "http://localhost:8080");
        CreateLinkRequest request = new CreateLinkRequest();
        request.setOriginalUrl("https://example.com/article");
        request.setCustomCode("launch-2026");

        CreateLinkResponse response = service.createLink(request, TestAccount.ID);
        assertEquals("launch-2026", savedCode.get());
        assertEquals("launch-2026", response.getShortCode());
        assertEquals("http://localhost:8080/s/launch-2026", response.getShortUrl());
    }
}

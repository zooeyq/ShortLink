package com.njust.shortlink;

import com.njust.shortlink.controller.AuthController;
import com.njust.shortlink.exception.GlobalExceptionHandler;
import com.njust.shortlink.mapper.UserMapper;
import com.njust.shortlink.pojo.User;
import com.njust.shortlink.utils.PasswordUtil;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllerTests {

    private User guts(int status) {
        User user = new User();
        user.setId(1L);
        user.setUsername("Guts");
        user.setPasswordHash(PasswordUtil.hashPassword("secret"));
        user.setNickname("Guts");
        user.setStatus(status);
        return user;
    }

    private UserMapper mapper(User user) {
        return new UserMapper() {
            @Override
            public Long selectActiveIdByUsername(String username) {
                return user != null && user.getStatus() == 0 ? user.getId() : null;
            }

            @Override
            public User selectForLogin(String username) {
                return user != null && user.getUsername().equals(username) ? user : null;
            }
        };
    }

    private MockMvc mvc(User user) {
        return MockMvcBuilders.standaloneSetup(new AuthController(mapper(user)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private MvcResult login(MockMvc mockMvc, String body) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn();
    }

    @Test
    void loginReturnsStringIdAndCreatesSession() throws Exception {
        MockMvc mockMvc = mvc(guts(0));
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\" Guts \",\"password\":\"secret\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.id").value("1"))
                .andExpect(jsonPath("$.data.username").value("Guts"))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andReturn();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session);
        assertNotNull(session.getAttribute("LOGIN_USER"));
        assertEquals(30 * 60, session.getMaxInactiveInterval());
    }

    @Test
    void wrongPasswordAndUnknownUserShareTheSameMessage() throws Exception {
        MockMvc mockMvc = mvc(guts(0));
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Guts\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("用户名或密码错误"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Nobody\",\"password\":\"secret\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.msg").value("用户名或密码错误"));
    }

    @Test
    void disabledUserCannotLogin() throws Exception {
        mvc(guts(1)).perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Guts\",\"password\":\"secret\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.msg").value("用户名或密码错误"));
    }

    @Test
    void blankUsernameIsRejectedWith400() throws Exception {
        mvc(guts(0)).perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"   \",\"password\":\"secret\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("用户名不能为空"));
    }

    @Test
    void meRequiresSessionAndReturnsCurrentUser() throws Exception {
        MockMvc mockMvc = mvc(guts(0));
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.msg").value("请先登录"));

        MvcResult login = login(mockMvc, "{\"username\":\"Guts\",\"password\":\"secret\"}");
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.id").value("1"))
                .andExpect(jsonPath("$.data.nickname").value("Guts"));
    }

    @Test
    void logoutInvalidatesSession() throws Exception {
        MockMvc mockMvc = mvc(guts(0));
        MvcResult login = login(mockMvc, "{\"username\":\"Guts\",\"password\":\"secret\"}");
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        mockMvc.perform(post("/api/auth/logout").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data").doesNotExist());

        assertTrue(session.isInvalid());
        assertNull(login.getRequest().getSession(false));
    }
}

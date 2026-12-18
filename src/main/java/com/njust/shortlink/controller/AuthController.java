package com.njust.shortlink.controller;

import com.njust.shortlink.mapper.UserMapper;
import com.njust.shortlink.pojo.Result;
import com.njust.shortlink.pojo.User;
import com.njust.shortlink.utils.PasswordUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.Serializable;

@RestController
@RequestMapping("/api/auth")
@Slf4j
public class AuthController {

    /** Session 与 request attribute 中保存当前登录用户的键。 */
    public static final String SESSION_USER = "LOGIN_USER";

    private final UserMapper userMapper;

    public AuthController(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    public record LoginRequest(
            @NotBlank(message = "用户名不能为空")
            @Size(max = 64, message = "用户名不能超过64个字符")
            String username,
            @NotBlank(message = "密码不能为空")
            @Size(max = 256, message = "密码不能超过256个字符")
            String password) {
    }

    /** id 用字符串返回，避免 Long 超出 JavaScript 安全整数范围。 */
    public record LoginUser(String id, String username, String nickname) implements Serializable {
    }

    private LoginUser profile(User user) {
        return new LoginUser(user.getId().toString(), user.getUsername(), user.getNickname());
    }

    @PostMapping("/login")
    public Result<LoginUser> login(@Valid @RequestBody LoginRequest body, HttpServletRequest request) {
        String username = body.username().trim();
        User user = userMapper.selectForLogin(username);
        log.info("login {} {}", username, user != null ? user.getId() : null);
        // 账号不存在、被禁用、密码错误统一提示，避免泄露账号是否存在。
        if (user == null
                || !Integer.valueOf(0).equals(user.getStatus())
                || !PasswordUtil.verifyPassword(body.password(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }

        // 登录成功后换一个新 Session，防止会话固定攻击。
        HttpSession oldSession = request.getSession(false);
        if (oldSession != null) {
            oldSession.invalidate();
        }
        LoginUser current = profile(user);
        HttpSession session = request.getSession(true);
        // 30 分钟无活动后 Session 自动失效。
        session.setMaxInactiveInterval(30 * 60);
        session.setAttribute(SESSION_USER, current);
        return Result.success(current);
    }

    @GetMapping("/me")
    public Result<LoginUser> me(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
        }
        Object saved = session.getAttribute(SESSION_USER);
        if (!(saved instanceof LoginUser current)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
        }

        // 每次重新查库，账号被禁用后已登录的会话也会立即失效。
        User user = userMapper.selectForLogin(current.username());
        if (user == null
                || !current.id().equals(user.getId().toString())
                || !Integer.valueOf(0).equals(user.getStatus())) {
            session.invalidate();
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "登录状态已失效");
        }
        return Result.success(profile(user));
    }

    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        // 幂等：没登录时调用也返回成功。
        return Result.success();
    }
}

package com.njust.shortlink.interceptor;

import com.njust.shortlink.controller.AuthController;
import com.njust.shortlink.controller.AuthController.LoginUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;

/**
 * 登录拦截器：校验用户是否已登录。
 * 未登录的请求将被拦截并返回 401，已登录的请求会放行并将用户信息放入 request 域中。
 */
@Component
public class LoginInterceptor implements HandlerInterceptor {

    /**
     * 在请求处理之前进行调用，用于登录状态校验。
     *
     * @param request  当前 HTTP 请求
     * @param response 当前 HTTP 响应
     * @param handler  即将被调用的处理器
     * @return true 表示放行（已登录），false 表示拦截（未登录）
     * @throws IOException 写入响应时可能抛出
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        // 获取当前会话，若不存在则为 null（不主动创建新会话）
        HttpSession session = request.getSession(false);
        // 从会话中取出已保存的登录用户
        Object saved = session == null ? null : session.getAttribute(AuthController.SESSION_USER);
        // 会话不存在或会话中没有有效的登录用户信息，视为未登录
        if (!(saved instanceof LoginUser current)) {
            // 返回 401 未授权状态码，并以 JSON 格式告知前端需要先登录
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":0,\"msg\":\"请先登录\",\"data\":null}");
            return false;
        }
        // 已登录：将用户信息放入 request 域，方便后续处理器直接使用
        request.setAttribute(AuthController.SESSION_USER, current);
        return true;
    }
}

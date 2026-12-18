package com.njust.shortlink;

import com.njust.shortlink.controller.AuthController;

/** 测试统一使用的本地测试账号，与 test-schema.sql 中的初始化账号保持一致。 */
final class TestAccount {
    static final long ID = 1L;
    static final String USERNAME = "testuser";
    static final String PASSWORD = "Test@2026!Init";
    static final String NICKNAME = "测试用户";
    static final String PASSWORD_HASH =
            "pbkdf2_sha256$600000$U2hvcnRMaW5rVGVzdDAxIQ==$hSJSUSJASsumHMPxpMdqmrdKIpTC6SxY0s/7QVrEYwo=";

    static AuthController.LoginUser loginUser() {
        return new AuthController.LoginUser(String.valueOf(ID), USERNAME, NICKNAME);
    }

    private TestAccount() {
    }
}

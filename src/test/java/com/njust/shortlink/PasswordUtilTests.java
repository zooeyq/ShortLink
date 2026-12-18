package com.njust.shortlink;

import com.njust.shortlink.utils.PasswordUtil;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PasswordUtilTests {
    @Test
    void verifiesTestAccountPasswordHash() {
        assertTrue(PasswordUtil.verifyPassword(TestAccount.PASSWORD, TestAccount.PASSWORD_HASH));
        assertFalse(PasswordUtil.verifyPassword("wrong", TestAccount.PASSWORD_HASH));
    }

    @Test
    void generatesRandomSaltAndSupportsUnicodePasswords() {
        String password = "测试Password!123";
        String first = PasswordUtil.hashPassword(password);
        String second = PasswordUtil.hashPassword(password);
        assertNotEquals(first, second);
        assertTrue(PasswordUtil.verifyPassword(password, first));
        assertTrue(PasswordUtil.verifyPassword(password, second));
    }

    @Test
    void invalidInputsAndCorruptedHashesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> PasswordUtil.hashPassword(" "));
        assertThrows(IllegalArgumentException.class, () -> PasswordUtil.hashPassword(null));
        assertThrows(IllegalArgumentException.class, () -> PasswordUtil.hashPassword("a".repeat(257)));
        assertFalse(PasswordUtil.verifyPassword(null, TestAccount.PASSWORD_HASH));
        for (String hash : new String[]{"", "invalid", "pbkdf2_sha256$999999999$AA==$AA==",
                "pbkdf2_sha256$0$AA==$AA==", "pbkdf2_sha256$600000$???$???", "sha256$600000$AA==$AA=="}) {
            assertFalse(PasswordUtil.verifyPassword("password", hash));
        }
    }
}

package com.njust.shortlink;

import com.njust.shortlink.utils.PasswordUtil;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PasswordUtilTests {
    private static final String INITIAL_HASH = "pbkdf2_sha256$600000$kI2eilT5goMhe4r5cl1eHQ==$uCx2sTB8Owpb0qaTv0Zl620C9lWp+d9ZwjYPYDwnmqc=";

    @Test
    void verifiesExistingDatabasePassword() {
        assertTrue(PasswordUtil.verifyPassword("Guts@2026!Init", INITIAL_HASH));
        assertFalse(PasswordUtil.verifyPassword("wrong", INITIAL_HASH));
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
        assertFalse(PasswordUtil.verifyPassword(null, INITIAL_HASH));
        for (String hash : new String[]{"", "invalid", "pbkdf2_sha256$999999999$AA==$AA==",
                "pbkdf2_sha256$0$AA==$AA==", "pbkdf2_sha256$600000$???$???", "sha256$600000$AA==$AA=="}) {
            assertFalse(PasswordUtil.verifyPassword("password", hash));
        }
    }
}

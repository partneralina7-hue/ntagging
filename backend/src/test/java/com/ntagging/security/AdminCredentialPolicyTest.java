package com.ntagging.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 锁定 BCrypt 入口的字符与长度边界，避免字符数合格但 UTF-8 字节超限时由编码器抛出 500。 */
class AdminCredentialPolicyTest {

    @Test
    void loginAcceptsOnlyBoundedUsernameAndPrintableAsciiPassword() {
        assertThat(AdminCredentialPolicy.isValidUsername("a".repeat(100))).isTrue();
        assertThat(AdminCredentialPolicy.isValidUsername("a".repeat(101))).isFalse();
        assertThat(AdminCredentialPolicy.isSupportedLoginPassword("A1!" + "x".repeat(69))).isTrue();
        assertThat(AdminCredentialPolicy.isSupportedLoginPassword("A1!" + "x".repeat(70))).isFalse();
        assertThat(AdminCredentialPolicy.isSupportedLoginPassword("Valid-Secret-42!é")).isFalse();
        assertThat(AdminCredentialPolicy.isSupportedLoginPassword("Valid Secret-42!")).isFalse();
    }

    @Test
    void acceptsPrintableAsciiPasswordsAtTwelveAndSeventyTwoCharacterBoundaries() {
        assertThat(AdminCredentialPolicy.isStrongPassword("Aa1!xxxxxxxx")).isTrue();
        assertThat(AdminCredentialPolicy.isStrongPassword("Aa1!" + "x".repeat(68))).isTrue();
    }

    @Test
    void rejectsOutsideLengthNonAsciiSpacesAndMissingAsciiCharacterClasses() {
        assertThat(AdminCredentialPolicy.isStrongPassword("Aa1!" + "x".repeat(7))).isFalse();
        assertThat(AdminCredentialPolicy.isStrongPassword("Aa1!" + "x".repeat(69))).isFalse();
        assertThat(AdminCredentialPolicy.isStrongPassword("Valid-Secret-42!é")).isFalse();
        assertThat(AdminCredentialPolicy.isStrongPassword("Valid Secret-42!")).isFalse();
        assertThat(AdminCredentialPolicy.isStrongPassword("lowercase-42!")).isFalse();
        assertThat(AdminCredentialPolicy.isStrongPassword("UPPERCASE-42!")).isFalse();
        assertThat(AdminCredentialPolicy.isStrongPassword("No-Digits-Here!")).isFalse();
        assertThat(AdminCredentialPolicy.isStrongPassword("NoSymbolsHere42")).isFalse();
    }
}

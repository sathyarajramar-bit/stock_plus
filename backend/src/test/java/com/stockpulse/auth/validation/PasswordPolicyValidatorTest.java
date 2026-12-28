package com.stockpulse.auth.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordPolicyValidatorTest {

    private final PasswordPolicyValidator validator = new PasswordPolicyValidator();

    @ParameterizedTest
    @ValueSource(strings = {"abcdefg1", "Tr4ding-desk", "पासवर्ड12345", "1234567a"})
    void acceptsPasswordsWithEnoughLengthALetterAndADigit(String password) {
        assertThat(validator.isValid(password, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc1", "abcdef1", "abcdefgh", "12345678", "--------"})
    void rejectsPasswordsThatAreTooShortOrLackALetterOrDigit(String password) {
        assertThat(validator.isValid(password, null)).isFalse();
    }

    @Test
    void rejectsNull() {
        assertThat(validator.isValid(null, null)).isFalse();
    }

    @Test
    void acceptsExactly72BytesAndRejects73() {
        assertThat(validator.isValid("a1" + "x".repeat(70), null)).isTrue();
        assertThat(validator.isValid("a1" + "x".repeat(71), null)).isFalse();
    }

    @Test
    void measuresTheLimitInBytesNotCharacters() {
        // 30 Devanagari letters are 90 bytes in UTF-8 although only 32 characters with the suffix.
        assertThat(validator.isValid("क".repeat(30) + "a1", null)).isFalse();
    }
}

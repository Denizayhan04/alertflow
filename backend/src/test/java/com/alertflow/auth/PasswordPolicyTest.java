package com.alertflow.auth;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordPolicyTest {

	@ParameterizedTest
	@ValueSource(strings = { "Parola12345", "abcdefghi1", "ığüşöçİĞÜ5", "1234567890a" })
	@DisplayName("FR-4.14.3 en az 10 karakter, bir harf ve bir rakam içeren parola kabul edilir")
	void accepts(String password) {
		assertThat(PasswordPolicy.isSatisfiedBy(password)).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "Kisa1", "abcdefghij", "1234567890", "Parola123" })
	@DisplayName("FR-4.14.3 kısa, harfsiz veya rakamsız parola reddedilir")
	void rejects(String password) {
		assertThat(PasswordPolicy.isSatisfiedBy(password)).isFalse();
	}

}

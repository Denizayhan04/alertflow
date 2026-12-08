package com.alertflow.auth;

/**
 * Parola politikası (FR-4.14.3): en az 10 karakter, en az bir harf ve bir rakam.
 */
public final class PasswordPolicy {

	public static final String MESSAGE_KEY = "validation.password.policy";

	private PasswordPolicy() {
	}

	public static boolean isSatisfiedBy(String password) {
		if (password == null || password.codePointCount(0, password.length()) < 10) {
			return false;
		}
		boolean letter = password.codePoints().anyMatch(Character::isLetter);
		boolean digit = password.codePoints().anyMatch(Character::isDigit);
		return letter && digit;
	}

}

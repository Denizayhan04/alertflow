package com.alertflow.auth;

import jakarta.validation.constraints.NotBlank;

record LoginRequest(@NotBlank(message = "{validation.required}") String email,
		@NotBlank(message = "{validation.required}") String password) {

	@Override
	public String toString() {
		return "LoginRequest[email=" + this.email + "]";
	}

}

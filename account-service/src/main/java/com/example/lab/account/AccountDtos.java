package com.example.lab.account;

import java.util.UUID;

/** Request and response shapes of the account API. No token: login only confirms the credentials. */
final class AccountDtos {

	private AccountDtos() {
	}

	record RegisterRequest(String email, String password, String name) {
	}

	record LoginRequest(String email, String password) {
	}

	record AccountResponse(UUID id, String email, String name) {
	}

	/** A stored account, including the password hash (never returned to a caller). */
	record AccountRow(UUID id, String email, String name, String passwordHash) {

		AccountResponse toResponse() {
			return new AccountResponse(id, email, name);
		}
	}
}

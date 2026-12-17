package com.example.lab.account;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.example.lab.account.AccountDtos.AccountRow;

@Repository
public class AccountRepository {

	private final JdbcClient jdbc;

	public AccountRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Throws DuplicateKeyException when the email is already registered. */
	public AccountRow insert(String email, String name, String passwordHash) {
		UUID id = UUID.randomUUID();
		jdbc.sql("INSERT INTO accounts (id, email, name, password_hash) VALUES (:id, :email, :name, :hash)")
				.param("id", id)
				.param("email", email)
				.param("name", name)
				.param("hash", passwordHash)
				.update();
		return new AccountRow(id, email, name, passwordHash);
	}

	public Optional<AccountRow> findByEmail(String email) {
		return jdbc.sql("SELECT id, email, name, password_hash FROM accounts WHERE email = :email")
				.param("email", email)
				.query(AccountRow.class)
				.optional();
	}

	public Optional<AccountRow> findById(UUID id) {
		return jdbc.sql("SELECT id, email, name, password_hash FROM accounts WHERE id = :id")
				.param("id", id)
				.query(AccountRow.class)
				.optional();
	}
}

package com.example.lab.account;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.example.lab.account.AccountDtos.AccountResponse;
import com.example.lab.account.AccountDtos.AccountRow;
import com.example.lab.account.AccountDtos.LoginRequest;
import com.example.lab.account.AccountDtos.RegisterRequest;

@Service
public class AccountService {

	static final int MIN_PASSWORD_LENGTH = 8;

	private final AccountRepository repository;
	private final PasswordEncoder encoder = new BCryptPasswordEncoder();

	public AccountService(AccountRepository repository) {
		this.repository = repository;
	}

	AccountResponse register(RegisterRequest request) {
		String email = normalise(request.email());
		if (email == null || !email.contains("@")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "a valid email is required");
		}
		if (request.password() == null || request.password().length() < MIN_PASSWORD_LENGTH) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "password must have at least " + MIN_PASSWORD_LENGTH + " characters");
		}
		if (request.name() == null || request.name().isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "name is required");
		}
		try {
			return repository.insert(email, request.name().trim(), encoder.encode(request.password())).toResponse();
		}
		catch (DuplicateKeyException e) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "an account with this email already exists");
		}
	}

	AccountResponse login(LoginRequest request) {
		Optional<AccountRow> account = repository.findByEmail(normalise(request.email()));
		if (account.isEmpty() || request.password() == null || !encoder.matches(request.password(), account.get().passwordHash())) {
			// the same answer for an unknown email and a wrong password
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "invalid email or password");
		}
		return account.get().toResponse();
	}

	AccountResponse get(UUID id) {
		return repository.findById(id)
				.map(AccountRow::toResponse)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "account " + id + " not found"));
	}

	private static String normalise(String email) {
		return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
	}
}

package com.example.lab.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import com.example.lab.account.AccountDtos.AccountResponse;
import com.example.lab.account.AccountDtos.AccountRow;
import com.example.lab.account.AccountDtos.LoginRequest;
import com.example.lab.account.AccountDtos.RegisterRequest;

class AccountServiceTest {

	private final AccountRepository repository = mock(AccountRepository.class);
	private final AccountService service = new AccountService(repository);

	@Test
	void registerStoresALowerCasedEmailAndAHashedPassword() {
		when(repository.insert(anyString(), anyString(), anyString())).thenAnswer(call ->
				new AccountRow(UUID.randomUUID(), call.getArgument(0), call.getArgument(1), call.getArgument(2)));

		AccountResponse response = service.register(new RegisterRequest("  Jane@Example.COM ", "correct horse", "Jane"));

		assertThat(response.email()).isEqualTo("jane@example.com");
		verify(repository).insert(eq("jane@example.com"), eq("Jane"), org.mockito.ArgumentMatchers.argThat(hash ->
				!hash.equals("correct horse") && new BCryptPasswordEncoder().matches("correct horse", hash)));
	}

	@Test
	void registerRejectsAShortPassword() {
		assertThatThrownBy(() -> service.register(new RegisterRequest("a@b.nl", "short", "A")))
				.isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void registerRejectsAnExistingEmailWithConflict() {
		when(repository.insert(anyString(), anyString(), anyString())).thenThrow(new DuplicateKeyException("duplicate"));

		assertThatThrownBy(() -> service.register(new RegisterRequest("a@b.nl", "long enough", "A")))
				.isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void loginSucceedsWithTheRightPassword() {
		String hash = new BCryptPasswordEncoder().encode("correct horse");
		UUID id = UUID.randomUUID();
		when(repository.findByEmail("jane@example.com")).thenReturn(Optional.of(new AccountRow(id, "jane@example.com", "Jane", hash)));

		AccountResponse response = service.login(new LoginRequest("Jane@Example.com", "correct horse"));

		assertThat(response.id()).isEqualTo(id);
	}

	@Test
	void loginGivesTheSameAnswerForAWrongPasswordAndAnUnknownEmail() {
		String hash = new BCryptPasswordEncoder().encode("correct horse");
		when(repository.findByEmail("jane@example.com")).thenReturn(Optional.of(new AccountRow(UUID.randomUUID(), "jane@example.com", "Jane", hash)));
		when(repository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.login(new LoginRequest("jane@example.com", "wrong")))
				.isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
		assertThatThrownBy(() -> service.login(new LoginRequest("nobody@example.com", "whatever")))
				.isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
	}

	@Test
	void unknownAccountIsNotFound() {
		UUID id = UUID.randomUUID();
		when(repository.findById(id)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.get(id))
				.isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
		org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).insert(any(), any(), any());
	}
}

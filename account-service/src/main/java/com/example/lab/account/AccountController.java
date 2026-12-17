package com.example.lab.account;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.lab.account.AccountDtos.AccountResponse;
import com.example.lab.account.AccountDtos.LoginRequest;
import com.example.lab.account.AccountDtos.RegisterRequest;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

	private final AccountService service;

	public AccountController(AccountService service) {
		this.service = service;
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	AccountResponse register(@RequestBody RegisterRequest request) {
		return service.register(request);
	}

	@PostMapping("/login")
	AccountResponse login(@RequestBody LoginRequest request) {
		return service.login(request);
	}

	@GetMapping("/{id}")
	AccountResponse get(@PathVariable UUID id) {
		return service.get(id);
	}
}

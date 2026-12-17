package com.example.lab.search;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class ProductControllerTest {

	private final ProductService service = mock(ProductService.class);
	private MockMvc mvc;

	@BeforeEach
	void setUp() {
		mvc = MockMvcBuilders.standaloneSetup(new ProductController(service)).build();
	}

	@Test
	void returnsAProductById() throws Exception {
		when(service.find("p1")).thenReturn(Optional.of(new Product("p1", "The Quiet Harbour", "Maren Voss", "d", new BigDecimal("12.99"), "fiction")));

		mvc.perform(get("/api/products/p1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("The Quiet Harbour"))
				.andExpect(jsonPath("$.price").value(12.99));
	}

	@Test
	void unknownProductIsNotFound() throws Exception {
		when(service.find("nope")).thenReturn(Optional.empty());

		mvc.perform(get("/api/products/nope")).andExpect(status().isNotFound());
	}

	@Test
	void searchPassesTheParametersOn() throws Exception {
		when(service.search("harbour", 1, 5)).thenReturn(new SearchResult(List.of(), 0, 1, 5));

		mvc.perform(get("/api/products").param("q", "harbour").param("page", "1").param("size", "5"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.total").value(0))
				.andExpect(jsonPath("$.page").value(1));
	}

	@Test
	void aProductWithoutANameIsRejected() throws Exception {
		mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content("{\"author\":\"x\"}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void createdProductIsReturnedWithItsId() throws Exception {
		when(service.save(any())).thenReturn(new Product("generated", "New", null, null, null, null));

		mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"New\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value("generated"));
	}
}

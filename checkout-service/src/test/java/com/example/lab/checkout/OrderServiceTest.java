package com.example.lab.checkout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.example.lab.checkout.CheckoutDtos.CartItem;
import com.example.lab.checkout.CheckoutDtos.OrderLine;
import com.example.lab.checkout.CheckoutDtos.OrderView;
import com.example.lab.checkout.CheckoutDtos.PlaceOrderRequest;
import com.example.lab.checkout.CheckoutDtos.ProductInfo;

class OrderServiceTest {

	private final CartRepository carts = mock(CartRepository.class);
	private final OrderRepository orders = mock(OrderRepository.class);
	private final ProductClient products = mock(ProductClient.class);
	private final AccountClient accounts = mock(AccountClient.class);
	private final OrderService service = new OrderService(carts, orders, products, accounts);

	private final UUID cartId = UUID.randomUUID();

	@Test
	void ordersAreTotalledFromTheCurrentProductPrices() {
		when(carts.status(cartId)).thenReturn(Optional.of("OPEN"));
		when(carts.items(cartId)).thenReturn(List.of(new CartItem("p1", 2), new CartItem("p2", 1)));
		when(products.find("p1")).thenReturn(Optional.of(new ProductInfo("p1", "First", new BigDecimal("12.99"))));
		when(products.find("p2")).thenReturn(Optional.of(new ProductInfo("p2", "Second", new BigDecimal("10.00"))));
		when(orders.create(eq(cartId), any(), any(), any())).thenAnswer(call ->
				Optional.of(new OrderView(UUID.randomUUID(), cartId, null, "CONFIRMED", call.getArgument(3), call.getArgument(2))));

		OrderView order = service.place(new PlaceOrderRequest(cartId, null));

		assertThat(order.total()).isEqualByComparingTo("35.98");
		assertThat(order.lines()).extracting(OrderLine::quantity).containsExactly(2, 1);
	}

	@Test
	void anEmptyCartCannotBeCheckedOut() {
		when(carts.status(cartId)).thenReturn(Optional.of("OPEN"));
		when(carts.items(cartId)).thenReturn(List.of());

		assertThatThrownBy(() -> service.place(new PlaceOrderRequest(cartId, null)))
				.isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
		verify(orders, never()).create(any(), any(), any(), any());
	}

	@Test
	void aCartThatIsAlreadyCheckedOutIsAConflict() {
		when(carts.status(cartId)).thenReturn(Optional.of("CHECKED_OUT"));

		assertThatThrownBy(() -> service.place(new PlaceOrderRequest(cartId, null)))
				.isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void anUnknownAccountIsRejectedBeforeAnythingIsStored() {
		UUID accountId = UUID.randomUUID();
		when(carts.status(cartId)).thenReturn(Optional.of("OPEN"));
		when(carts.items(cartId)).thenReturn(List.of(new CartItem("p1", 1)));
		when(accounts.exists(accountId)).thenReturn(false);

		assertThatThrownBy(() -> service.place(new PlaceOrderRequest(cartId, accountId)))
				.isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
		verify(orders, never()).create(any(), any(), any(), any());
	}

	@Test
	void aProductThatDisappearedFromTheIndexIsRejected() {
		when(carts.status(cartId)).thenReturn(Optional.of("OPEN"));
		when(carts.items(cartId)).thenReturn(List.of(new CartItem("gone", 1)));
		when(products.find("gone")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.place(new PlaceOrderRequest(cartId, null)))
				.isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void aProductWithoutAPriceCannotBeOrdered() {
		when(carts.status(cartId)).thenReturn(Optional.of("OPEN"));
		when(carts.items(cartId)).thenReturn(List.of(new CartItem("p1", 1)));
		when(products.find("p1")).thenReturn(Optional.of(new ProductInfo("p1", "No price", null)));

		assertThatThrownBy(() -> service.place(new PlaceOrderRequest(cartId, null)))
				.isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
	}
}

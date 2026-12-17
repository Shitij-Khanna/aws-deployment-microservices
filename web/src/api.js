// Every call goes through the gateway; its address comes from /config.js (runtime configuration).
export const apiBaseUrl = () => (window.APP_CONFIG && window.APP_CONFIG.apiBaseUrl) || '';

async function request(path, options = {}) {
	const response = await fetch(apiBaseUrl() + path, {
		headers: { 'Content-Type': 'application/json' },
		...options,
	});
	const text = await response.text();
	const data = text ? JSON.parse(text) : null;
	if (!response.ok) {
		throw new Error((data && (data.message || data.error)) || `Request failed (${response.status})`);
	}
	return data;
}

const post = (path, body) => request(path, { method: 'POST', body: JSON.stringify(body ?? {}) });

export const api = {
	search: (q, page = 0, size = 8) =>
		request(`/api/products?q=${encodeURIComponent(q)}&page=${page}&size=${size}`),
	product: (id) => request(`/api/products/${encodeURIComponent(id)}`),
	register: (email, password, name) => post('/api/accounts/register', { email, password, name }),
	login: (email, password) => post('/api/accounts/login', { email, password }),
	createCart: () => post('/api/carts'),
	getCart: (id) => request(`/api/carts/${id}`),
	addItem: (cartId, productId, quantity = 1) => post(`/api/carts/${cartId}/items`, { productId, quantity }),
	placeOrder: (cartId, accountId) => post('/api/orders', { cartId, accountId: accountId ?? null }),
};

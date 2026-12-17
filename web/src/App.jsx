import { useEffect, useState } from 'react';
import { api, apiBaseUrl } from './api.js';

const money = (value) => (value == null ? '-' : `€ ${Number(value).toFixed(2)}`);
const saved = (key) => localStorage.getItem(key);

export default function App() {
	const [tab, setTab] = useState('search');
	const [cartId, setCartId] = useState(() => saved('cartId'));
	const [account, setAccount] = useState(() => JSON.parse(saved('account') || 'null'));
	const [notice, setNotice] = useState(null);

	const say = (text, error = false) => setNotice({ text, error });

	const ensureCart = async () => {
		if (cartId) return cartId;
		const cart = await api.createCart();
		localStorage.setItem('cartId', cart.id);
		setCartId(cart.id);
		return cart.id;
	};

	const addToCart = async (product) => {
		try {
			const id = await ensureCart();
			await api.addItem(id, product.id, 1);
			say(`Added "${product.name}" to the cart`);
		} catch (e) {
			say(e.message, true);
		}
	};

	const newCart = () => {
		localStorage.removeItem('cartId');
		setCartId(null);
	};

	const signedIn = (acc) => {
		localStorage.setItem('account', JSON.stringify(acc));
		setAccount(acc);
	};

	const signOut = () => {
		localStorage.removeItem('account');
		setAccount(null);
	};

	return (
		<div className="page">
			<header>
				<h1>Test Website</h1>
				<nav>
					{['search', 'cart', 'account'].map((name) => (
						<button key={name} className={tab === name ? 'active' : ''} onClick={() => { setTab(name); setNotice(null); }}>
							{name === 'account' && account ? `Hi ${account.name}` : name}
						</button>
					))}
				</nav>
			</header>

			{notice && <p className={notice.error ? 'notice error' : 'notice'}>{notice.text}</p>}

			{tab === 'search' && <Search onAdd={addToCart} />}
			{tab === 'cart' && <Cart cartId={cartId} account={account} onOrdered={newCart} say={say} />}
			{tab === 'account' && <Account account={account} onSignedIn={signedIn} onSignOut={signOut} say={say} />}

			<footer>API: {apiBaseUrl()}</footer>
		</div>
	);
}

function Search({ onAdd }) {
	const [q, setQ] = useState('');
	const [page, setPage] = useState(0);
	const [result, setResult] = useState(null);
	const [error, setError] = useState(null);
	const [selected, setSelected] = useState(null);

	useEffect(() => {
		api.search(q, page)
			.then((data) => { setResult(data); setError(null); })
			.catch((e) => setError(e.message));
	}, [q, page]);

	const pages = result ? Math.max(1, Math.ceil(result.total / result.size)) : 1;

	return (
		<section>
			<input
				type="search"
				placeholder="Search by title or author"
				value={q}
				onChange={(e) => { setQ(e.target.value); setPage(0); setSelected(null); }}
			/>
			{error && <p className="notice error">{error}</p>}
			{result && <p className="muted">{result.total} products</p>}
			<ul className="list">
				{result?.items.map((p) => (
					<li key={p.id}>
						<div onClick={() => api.product(p.id).then(setSelected).catch(() => {})} className="link">
							<strong>{p.name}</strong>
							<span className="muted"> {p.author}</span>
						</div>
						<span>{money(p.price)}</span>
						<button onClick={() => onAdd(p)}>Add to cart</button>
					</li>
				))}
			</ul>
			{selected && (
				<aside className="detail">
					<h3>{selected.name}</h3>
					<p className="muted">{selected.author} - {selected.category}</p>
					<p>{selected.description}</p>
					<p><strong>{money(selected.price)}</strong></p>
				</aside>
			)}
			<div className="pager">
				<button disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
				<span>Page {page + 1} of {pages}</span>
				<button disabled={page + 1 >= pages} onClick={() => setPage(page + 1)}>Next</button>
			</div>
		</section>
	);
}

function Cart({ cartId, account, onOrdered, say }) {
	const [cart, setCart] = useState(null);
	const [names, setNames] = useState({});
	const [order, setOrder] = useState(null);

	useEffect(() => {
		if (!cartId) { setCart(null); return; }
		api.getCart(cartId).then(async (data) => {
			setCart(data);
			const entries = await Promise.all(data.items.map((i) => api.product(i.productId).then((p) => [i.productId, p]).catch(() => [i.productId, null])));
			setNames(Object.fromEntries(entries));
		}).catch((e) => say(e.message, true));
	}, [cartId]);

	const place = async () => {
		try {
			const placed = await api.placeOrder(cartId, account?.id);
			setOrder(placed);
			onOrdered();
			say('Order placed');
		} catch (e) {
			say(e.message, true);
		}
	};

	if (order) {
		return (
			<section>
				<h2>Order confirmed</h2>
				<p className="muted">Order {order.id}</p>
				<ul className="list">
					{order.lines.map((l) => (
						<li key={l.productId}><span>{l.quantity} x {l.name}</span><span>{money(l.unitPrice * l.quantity)}</span></li>
					))}
				</ul>
				<p><strong>Total {money(order.total)}</strong></p>
			</section>
		);
	}

	if (!cart || cart.items.length === 0) return <section><p className="muted">Your cart is empty.</p></section>;

	return (
		<section>
			<h2>Cart</h2>
			<ul className="list">
				{cart.items.map((i) => (
					<li key={i.productId}>
						<span>{i.quantity} x {names[i.productId]?.name ?? i.productId}</span>
						<span>{money(names[i.productId]?.price * i.quantity)}</span>
					</li>
				))}
			</ul>
			<button onClick={place}>Place order{account ? ` as ${account.name}` : ' as guest'}</button>
		</section>
	);
}

function Account({ account, onSignedIn, onSignOut, say }) {
	const [form, setForm] = useState({ name: '', email: '', password: '' });
	const change = (field) => (e) => setForm({ ...form, [field]: e.target.value });

	if (account) {
		return (
			<section>
				<h2>{account.name}</h2>
				<p className="muted">{account.email}</p>
				<button onClick={onSignOut}>Sign out</button>
			</section>
		);
	}

	const submit = (action) => async (e) => {
		e.preventDefault();
		try {
			const result = action === 'register'
				? await api.register(form.email, form.password, form.name)
				: await api.login(form.email, form.password);
			onSignedIn(result);
			say(action === 'register' ? 'Account created' : 'Signed in');
		} catch (err) {
			say(err.message, true);
		}
	};

	return (
		<section className="two">
			<form onSubmit={submit('login')}>
				<h2>Sign in</h2>
				<input placeholder="Email" value={form.email} onChange={change('email')} />
				<input type="password" placeholder="Password" value={form.password} onChange={change('password')} />
				<button type="submit">Sign in</button>
			</form>
			<form onSubmit={submit('register')}>
				<h2>Register</h2>
				<input placeholder="Name" value={form.name} onChange={change('name')} />
				<input placeholder="Email" value={form.email} onChange={change('email')} />
				<input type="password" placeholder="Password (min 8 characters)" value={form.password} onChange={change('password')} />
				<button type="submit">Create account</button>
			</form>
		</section>
	);
}

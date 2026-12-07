const shopState = {
	mode: 'RETAIL',
	categories: [],
	products: [],
	selectedCategory: '',
	search: '',
	sort: 'featured',
	selectedVariants: {},
	cart: [],
	paymentAccounts: [],
	payMode: 'CASH',
	onlineTab: 'MFS',
	selectedPaymentAccountId: null,
	user: null,
	pendingCartAdd: null,
	lastOrder: null
};

const BDT = new Intl.NumberFormat('en-BD', {
	style: 'currency',
	currency: 'BDT',
	maximumFractionDigits: 2
});

function money(v) {
	return BDT.format(Number(v || 0));
}

function esc(s) {
	if (s === null || s === undefined) return '';
	return String(s)
		.replace(/&/g, '&amp;')
		.replace(/</g, '&lt;')
		.replace(/>/g, '&gt;')
		.replace(/"/g, '&quot;');
}

function showToast(msg, type = 'success') {
	const stack = document.getElementById('shop-toasts');
	const el = document.createElement('div');
	el.className = `toast ${type}`;
	el.textContent = msg;
	stack.appendChild(el);
	setTimeout(() => {
		el.classList.add('toast-leaving');
		setTimeout(() => el.remove(), 250);
	}, 3300);
}

function showBigBagDropAnimation(product, variant, qty) {
	const existing = document.getElementById('big-bag-overlay');
	if (existing) existing.remove();

	const overlay = document.createElement('div');
	overlay.id = 'big-bag-overlay';
	overlay.className = 'big-bag-overlay';

	const productVisual = product.imageUrl
		? `<img src="${esc(product.imageUrl)}" alt="${esc(product.name)}" class="big-bag-product-img" />`
		: `<div class="big-bag-product-fallback"><span>👕</span><div>${esc(product.styleCode)}</div></div>`;

	overlay.innerHTML = `
		<div class="big-bag-card">
			<div class="big-bag-stage">
				<span class="big-bag-sparkle s1"></span>
				<span class="big-bag-sparkle s2"></span>
				<span class="big-bag-sparkle s3"></span>
				<span class="big-bag-sparkle s4"></span>

				<div class="big-bag-assembly">
					<div class="big-bag-handle-back"></div>
					<div class="big-bag-back"></div>

					<div class="big-bag-product-wrap">
						${productVisual}
					</div>

					<div class="big-bag-handle-front"></div>
					<div class="big-bag-front">
						<div class="big-bag-logo">LT</div>
						<div class="big-bag-logo-sub">LoomTrack</div>
						<div class="big-bag-check">✓</div>
					</div>
				</div>
			</div>
			<div class="big-bag-label">Added to Your Bag!</div>
			<div class="big-bag-meta">${esc(product.name)} · ${esc(variant.size)} / ${esc(variant.color)} (×${qty})</div>
		</div>
	`;

	const closeOverlay = () => {
		if (overlay.dataset.closing) return;
		overlay.dataset.closing = '1';
		overlay.classList.add('exiting');
		setTimeout(() => overlay.remove(), 330);
	};

	overlay.addEventListener('click', closeOverlay);
	document.body.appendChild(overlay);
	setTimeout(closeOverlay, 1650);
}

function showAddToBagToast(productName, variantInfo, qty) {
	const stack = document.getElementById('shop-toasts');
	const el = document.createElement('div');
	el.className = 'toast toast-bag';
	el.innerHTML = `
		<div class="bag-anim-stage" aria-hidden="true">
			<svg class="bag-anim-svg" viewBox="0 0 32 32" fill="none">
				<g class="bag-drop-item">
					<path d="M12.5 5.5L14.2 4.5H17.8L19.5 5.5L21 8L19.2 9.2L18.4 8.2V13H13.6V8.2L12.8 9.2L11 8L12.5 5.5Z" fill="#a5b4fc" stroke="#e0e7ff" stroke-width="1"/>
				</g>
				<g class="bag-body-group">
					<path d="M12 12V10.5C12 8.29 13.79 6.5 16 6.5C18.21 6.5 20 8.29 20 10.5V12" stroke="#6ee7b7" stroke-width="2" stroke-linecap="round"/>
					<path d="M7.5 12H24.5L23.2 26.2C23.08 27.22 22.22 28 21.19 28H10.81C9.78 28 8.92 27.22 8.8 26.2L7.5 12Z" fill="#10b981" stroke="#a7f3d0" stroke-width="1.4" stroke-linejoin="round"/>
					<path d="M11 16H21" stroke="#065f46" stroke-width="1.5" stroke-linecap="round" opacity="0.45"/>
				</g>
			</svg>
			<span class="bag-check-dot">✓</span>
		</div>
		<div class="toast-bag-copy">
			<div class="toast-bag-title">Added to Bag <span class="toast-qty-pill">×${qty}</span></div>
			<div class="toast-bag-sub">${esc(productName)} · ${esc(variantInfo)}</div>
		</div>
		<button type="button" class="toast-view-bag">View Bag</button>
	`;

	const dismiss = () => {
		if (el.dataset.closing) return;
		el.dataset.closing = '1';
		el.classList.add('toast-leaving');
		setTimeout(() => el.remove(), 240);
	};

	el.querySelector('.toast-view-bag').addEventListener('click', () => {
		dismiss();
		openCart();
	});

	stack.appendChild(el);
	setTimeout(dismiss, 3800);

	const cartBtn = document.getElementById('btn-open-cart');
	if (cartBtn) {
		cartBtn.classList.remove('cart-pop');
		void cartBtn.offsetWidth;
		cartBtn.classList.add('cart-pop');
	}
}

const CARD_PALETTES = [
	'linear-gradient(135deg, #2e1065, #5b21b6)',
	'linear-gradient(135deg, #4c1d95, #7c3aed)',
	'linear-gradient(135deg, #3b0764, #9333ea)',
	'linear-gradient(135deg, #581c87, #a855f7)',
	'linear-gradient(135deg, #1e1038, #6d28d9)'
];

function isClientUser() {
	return shopState.user?.role === 'CLIENT';
}

function isInternalUser() {
	const r = shopState.user?.role;
	return r === 'ADMIN' || r === 'MANAGER' || r === 'STAFF';
}

/* ==================== AUTH (LOGIN / REGISTER / FORGOT / MY ORDERS) ==================== */
async function checkCurrentUser() {
	try {
		const res = await fetch('/api/auth/me', { credentials: 'same-origin' });
		if (res.ok) {
			shopState.user = await res.json();
		} else {
			shopState.user = null;
		}
	} catch (_) {
		shopState.user = null;
	}
	updateAuthHeader();
	if (shopState.products.length) {
		renderProducts();
	}
}

function updateAuthHeader() {
	const guestBox = document.getElementById('guest-auth-actions');
	const userBox = document.getElementById('user-auth-actions');
	const erpBtn = document.getElementById('btn-go-erp');
	const myOrdersBtn = document.getElementById('btn-my-orders');
	const userPill = document.getElementById('header-user-pill');
	const cartBtn = document.getElementById('btn-open-cart');
	const trackBtn = document.getElementById('btn-open-track');
	const footerTrackBtn = document.getElementById('footer-track-btn');
	const u = shopState.user;

	const clientLoggedIn = isClientUser();
	const internal = isInternalUser();

	if (cartBtn) cartBtn.classList.toggle('hidden', !clientLoggedIn);
	if (trackBtn) trackBtn.classList.toggle('hidden', !clientLoggedIn);
	if (footerTrackBtn) footerTrackBtn.classList.toggle('hidden', !clientLoggedIn);

	if (!u) {
		guestBox.classList.remove('hidden');
		userBox.classList.add('hidden');
		togglePreviewNotice(false);
		return;
	}

	guestBox.classList.add('hidden');
	userBox.classList.remove('hidden');
	userPill.textContent = internal ? `👤 ${u.fullName} (${u.role})` : `👤 ${u.fullName}`;
	erpBtn.classList.toggle('hidden', !internal);
	myOrdersBtn.classList.toggle('hidden', !clientLoggedIn);
	togglePreviewNotice(internal);
}

function togglePreviewNotice(show) {
	let banner = document.getElementById('staff-preview-banner');
	if (!show) {
		if (banner) banner.remove();
		return;
	}
	if (!banner) {
		banner = document.createElement('div');
		banner.id = 'staff-preview-banner';
		banner.className = 'wholesale-banner';
		banner.innerHTML = '<strong>👁️ Storefront Preview Mode</strong> — You are signed in as internal ERP staff. You can inspect how dresses appear to clients, while ordering is disabled for Admin/Manager/Staff accounts.';
		const grid = document.getElementById('product-grid');
		if (grid && grid.parentNode) {
			grid.parentNode.insertBefore(banner, grid);
		}
	}
}

function prefillCheckoutFromUser() {
	const u = shopState.user;
	if (!u) return;
	const nameEl = document.getElementById('co-name');
	const phoneEl = document.getElementById('co-phone');
	const emailEl = document.getElementById('co-email');
	const addrEl = document.getElementById('co-address');
	if (nameEl && !nameEl.value && u.fullName) nameEl.value = u.fullName;
	if (phoneEl && !phoneEl.value && u.phone) phoneEl.value = u.phone;
	if (emailEl && !emailEl.value && u.email) emailEl.value = u.email;
	if (addrEl && !addrEl.value && u.address) addrEl.value = u.address;
}

window.openLoginModal = function() {
	openShopModal('Sign In to LoomTrack', `
		<form id="home-login-form" class="auth-form">
			<div class="field">
				<label for="hl-user">Username or Email *</label>
				<input id="hl-user" name="username" type="text" placeholder="Enter your username or email" required autocomplete="username" />
			</div>
			<div class="field">
				<div style="display:flex;justify-content:space-between;align-items:center">
					<label for="hl-pass">Password *</label>
					<button type="button" class="link-btn" style="font-size:12px" onclick="openForgotPasswordModal()">Forgot Password?</button>
				</div>
				<input id="hl-pass" name="password" type="password" placeholder="Enter your password" required autocomplete="current-password" />
			</div>
			<div id="hl-error" class="alert-error hidden"></div>
			<button type="submit" class="btn btn-primary btn-block" id="hl-submit">Sign In</button>
			<div class="auth-switch-row">
				New client? Don&apos;t have an account yet?
				<button type="button" class="link-btn" onclick="openRegisterModal()">Register Now &rarr;</button>
			</div>
		</form>
	`);

	document.getElementById('home-login-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		const errEl = document.getElementById('hl-error');
		errEl.classList.add('hidden');
		const btn = document.getElementById('hl-submit');
		btn.disabled = true;
		btn.textContent = 'Signing in...';
		const fd = Object.fromEntries(new FormData(e.target));
		try {
			const res = await fetch('/api/auth/login', {
				method: 'POST',
				credentials: 'same-origin',
				headers: { 'Content-Type': 'application/json' },
				body: JSON.stringify({ username: fd.username, password: fd.password })
			});
			const data = await res.json();
			if (!res.ok) throw new Error(data.message || 'Invalid username or password.');

			if (data.role === 'ADMIN' || data.role === 'MANAGER' || data.role === 'STAFF') {
				window.location.href = '/erp';
				return;
			}
			shopState.user = data;
			updateAuthHeader();
			renderProducts();
			closeShopModal();
			showToast(`Welcome back, ${data.fullName}!`);
			flushPendingCartAdd();
		} catch (err) {
			errEl.textContent = err.message;
			errEl.classList.remove('hidden');
			btn.disabled = false;
			btn.textContent = 'Sign In';
		}
	});
};

window.openRegisterModal = function() {
	openShopModal('Client Registration', `
		<form id="home-reg-form" class="auth-form">
			<p class="auth-subtitle">Create your client account for faster checkout and instant order history.</p>
			<div class="form-grid">
				<div class="field">
					<label>Full Name / Shop Name *</label>
					<input name="fullName" type="text" placeholder="e.g. Ayesha Siddika" required />
				</div>
				<div class="field">
					<label>Username *</label>
					<input name="username" type="text" minlength="3" placeholder="e.g. ayesha01" required />
				</div>
				<div class="field">
					<label>Email *</label>
					<input name="email" type="email" placeholder="you@example.com" required />
				</div>
				<div class="field">
					<label>Phone Number *</label>
					<input name="phone" type="text" placeholder="+880 1712-000000" required />
				</div>
				<div class="field full">
					<label>Delivery Address *</label>
					<input name="address" type="text" placeholder="House, Road, Area, City" required />
				</div>
				<div class="field">
					<label>Password (min 6 chars) *</label>
					<input name="password" id="reg-pass" type="password" minlength="6" required />
				</div>
				<div class="field">
					<label>Confirm Password *</label>
					<input name="confirmPassword" id="reg-confirm" type="password" minlength="6" required />
				</div>
			</div>
			<div id="reg-error" class="alert-error hidden"></div>
			<button type="submit" class="btn btn-primary btn-block" id="reg-submit">Create Client Account</button>
			<div class="auth-switch-row">
				Already registered?
				<button type="button" class="link-btn" onclick="openLoginModal()">Sign In instead</button>
			</div>
		</form>
	`);

	document.getElementById('home-reg-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		const errEl = document.getElementById('reg-error');
		errEl.classList.add('hidden');
		const fd = Object.fromEntries(new FormData(e.target));
		if (fd.password !== fd.confirmPassword) {
			errEl.textContent = 'Passwords do not match.';
			errEl.classList.remove('hidden');
			return;
		}
		const btn = document.getElementById('reg-submit');
		btn.disabled = true;
		btn.textContent = 'Creating Account...';
		try {
			const res = await fetch('/api/auth/register', {
				method: 'POST',
				credentials: 'same-origin',
				headers: { 'Content-Type': 'application/json' },
				body: JSON.stringify({
					fullName: fd.fullName,
					username: fd.username,
					email: fd.email,
					phone: fd.phone,
					address: fd.address,
					password: fd.password
				})
			});
			const data = await res.json();
			if (!res.ok) throw new Error(data.message || 'Registration failed.');

			shopState.user = data;
			updateAuthHeader();
			renderProducts();
			closeShopModal();
			showToast(`Welcome to LoomTrack, ${data.fullName}!`);
			flushPendingCartAdd();
		} catch (err) {
			errEl.textContent = err.message;
			errEl.classList.remove('hidden');
			btn.disabled = false;
			btn.textContent = 'Create Client Account';
		}
	});
};

window.openForgotPasswordModal = function() {
	openShopModal('Forgot Password', `
		<form id="fp-step1" class="auth-form">
			<p class="auth-subtitle">Enter your registered <strong>Username</strong> or <strong>Email</strong> to generate a 6-digit password reset code.</p>
			<div class="field">
				<label>Username or Email *</label>
				<input id="fp-identifier" type="text" placeholder="Enter your username or email" required />
			</div>
			<div id="fp-err1" class="alert-error hidden"></div>
			<button type="submit" class="btn btn-primary btn-block">Generate Reset Code</button>
		</form>

		<div id="fp-code-banner" class="reset-code-banner hidden"></div>

		<form id="fp-step2" class="auth-form hidden" style="margin-top:14px">
			<div class="form-grid">
				<div class="field full">
					<label>6-Digit Reset Code *</label>
					<input id="fp-code" type="text" maxlength="6" placeholder="Enter 6-digit code" required />
				</div>
				<div class="field">
					<label>New Password (min 6) *</label>
					<input id="fp-new-pass" type="password" minlength="6" required />
				</div>
				<div class="field">
					<label>Confirm Password *</label>
					<input id="fp-confirm-pass" type="password" minlength="6" required />
				</div>
			</div>
			<div id="fp-err2" class="alert-error hidden"></div>
			<button type="submit" class="btn btn-primary btn-block">Reset Password</button>
		</form>

		<div class="auth-switch-row" style="margin-top:14px">
			Remembered your password?
			<button type="button" class="link-btn" onclick="openLoginModal()">Back to Login</button>
		</div>
	`);

	let savedIdentifier = '';
	document.getElementById('fp-step1').addEventListener('submit', async (e) => {
		e.preventDefault();
		const errEl = document.getElementById('fp-err1');
		errEl.classList.add('hidden');
		savedIdentifier = document.getElementById('fp-identifier').value.trim();
		try {
			const res = await fetch('/api/auth/forgot-password', {
				method: 'POST',
				headers: { 'Content-Type': 'application/json' },
				body: JSON.stringify({ identifier: savedIdentifier })
			});
			const data = await res.json();
			if (!res.ok) throw new Error(data.message || 'Could not generate reset code.');
			const banner = document.getElementById('fp-code-banner');
			banner.innerHTML = `<strong>Verification Reset Code:</strong> <code>${esc(data.resetCode)}</code><div style="font-size:11.5px;margin-top:4px">${esc(data.message)}</div>`;
			banner.classList.remove('hidden');
			document.getElementById('fp-code').value = data.resetCode;
			document.getElementById('fp-step2').classList.remove('hidden');
		} catch (err) {
			errEl.textContent = err.message;
			errEl.classList.remove('hidden');
		}
	});

	document.getElementById('fp-step2').addEventListener('submit', async (e) => {
		e.preventDefault();
		const errEl = document.getElementById('fp-err2');
		errEl.classList.add('hidden');
		const np = document.getElementById('fp-new-pass').value;
		const cp = document.getElementById('fp-confirm-pass').value;
		if (np !== cp) {
			errEl.textContent = 'Passwords do not match.';
			errEl.classList.remove('hidden');
			return;
		}
		try {
			const res = await fetch('/api/auth/reset-password', {
				method: 'POST',
				headers: { 'Content-Type': 'application/json' },
				body: JSON.stringify({
					identifier: savedIdentifier,
					resetCode: document.getElementById('fp-code').value.trim(),
					newPassword: np
				})
			});
			const data = await res.json();
			if (!res.ok) throw new Error(data.message || 'Failed to reset password.');
			showToast('Password reset! Sign in with your new password.');
			openLoginModal();
		} catch (err) {
			errEl.textContent = err.message;
			errEl.classList.remove('hidden');
		}
	});
};

async function openMyOrdersModal() {
	openShopModal('My Orders & Invoices', '<div style="text-align:center;color:var(--muted);padding:20px">Loading your orders...</div>', { wide: true });
	try {
		const res = await fetch('/api/storefront/my-orders', { credentials: 'same-origin' });
		const orders = await res.json();
		if (!res.ok) throw new Error(orders.message || 'Unable to load orders.');

		if (!orders.length) {
			document.getElementById('shop-modal-body').innerHTML =
				'<div style="text-align:center;color:var(--muted);padding:28px">You have not placed any orders yet.</div>';
			return;
		}
		window.__myOrdersCache = orders;
		document.getElementById('shop-modal-body').innerHTML = `
			<table class="receipt-table">
				<thead><tr><th>Invoice</th><th>Date</th><th>Status</th><th>Payment</th><th>TrxID</th><th class="num">Total</th><th></th></tr></thead>
				<tbody>
					${orders.map(o => `
						<tr>
							<td><strong>${esc(o.invoiceNumber)}</strong></td>
							<td>${esc(o.orderDate)}</td>
							<td><span class="status-badge ${o.status === 'CANCELLED' ? 'danger' : ''}">${esc(o.status)}</span></td>
							<td><span class="status-badge ${o.paymentStatus === 'PAID' ? '' : 'warn'}">${esc(o.paymentStatus)}</span></td>
							<td><code>${esc(o.transactionId || '—')}</code></td>
							<td class="num"><strong>${money(o.totalAmount)}</strong></td>
							<td><button type="button" class="btn btn-outline" style="padding:4px 9px;font-size:12px" onclick="viewMyOrderReceipt(${o.id})">Receipt</button></td>
						</tr>
					`).join('')}
				</tbody>
			</table>
		`;
	} catch (err) {
		document.getElementById('shop-modal-body').innerHTML = `<div class="alert-error">${esc(err.message)}</div>`;
	}
}

window.viewMyOrderReceipt = function(orderId) {
	const o = (window.__myOrdersCache || []).find(x => x.id === orderId);
	if (o) showOrderReceiptModal(o, `Invoice ${o.invoiceNumber}`);
};

async function fetchCatalog() {
	const res = await fetch('/api/storefront/catalog');
	if (!res.ok) throw new Error('Unable to load clothing catalog.');
	const data = await res.json();
	shopState.categories = data.categories || [];
	shopState.products = data.products || [];

	shopState.products.forEach(p => {
		if (!shopState.selectedVariants[p.id] && p.variants.length) {
			const firstInStock = p.variants.find(v => v.availableStock > 0) || p.variants[0];
			shopState.selectedVariants[p.id] = firstInStock.id;
		}
	});

	updateHeroStats();
	renderCategories();
	renderProducts();
}

function updateHeroStats() {
	const totalStyles = shopState.products.length;
	const totalUnits = shopState.products.reduce((acc, p) => acc + p.totalAvailableStock, 0);
	document.getElementById('stat-styles').textContent = totalStyles;
	document.getElementById('stat-units').textContent = `${totalUnits} pcs`;
}

function setMode(mode) {
	shopState.mode = mode;
	document.querySelectorAll('.mode-btn').forEach(btn => {
		btn.classList.toggle('active', btn.dataset.mode === mode);
	});
	const isWholesale = mode === 'WHOLESALE';
	document.getElementById('wholesale-banner').classList.toggle('hidden', !isWholesale);
	document.getElementById('hero-mode-pill').textContent = isWholesale
		? 'WHOLESALE TRADE PORTAL · BULK BOUTIQUE PRICING'
		: 'RETAIL COLLECTION · DIRECT FROM WAREHOUSE';
	document.getElementById('btn-hero-wholesale').textContent = isWholesale
		? 'Switch to Retail Pricing'
		: 'Switch to Wholesale Pricing';
	document.getElementById('drawer-mode-label').textContent = isWholesale
		? 'Wholesale Order (Min. 5 pcs)'
		: 'Retail Order';

	renderProducts();
	renderCart();
}

function renderCategories() {
	const box = document.getElementById('category-pills');
	box.innerHTML = `
		<button type="button" class="cat-pill ${shopState.selectedCategory === '' ? 'active' : ''}" data-cat="">All Collections</button>
		${shopState.categories.map(c => `
			<button type="button" class="cat-pill ${String(shopState.selectedCategory) === String(c.id) ? 'active' : ''}" data-cat="${c.id}">
				${esc(c.name)}
			</button>
		`).join('')}
	`;
	box.querySelectorAll('.cat-pill').forEach(btn => {
		btn.addEventListener('click', () => {
			shopState.selectedCategory = btn.dataset.cat;
			renderCategories();
			renderProducts();
		});
	});
}

function activePrice(variant) {
	return shopState.mode === 'WHOLESALE' ? Number(variant.wholesalePrice) : Number(variant.retailPrice);
}

function renderProducts() {
	const grid = document.getElementById('product-grid');
	const q = shopState.search.trim().toLowerCase();

	let list = shopState.products.filter(p => {
		const matchCat = !shopState.selectedCategory || String(p.categoryId) === String(shopState.selectedCategory);
		const matchQuery = !q ||
			p.name.toLowerCase().includes(q) ||
			(p.brand || '').toLowerCase().includes(q) ||
			(p.fabric || '').toLowerCase().includes(q) ||
			p.styleCode.toLowerCase().includes(q) ||
			p.variants.some(v => v.sku.toLowerCase().includes(q) || v.color.toLowerCase().includes(q));
		return matchCat && matchQuery;
	});

	if (shopState.sort === 'price-asc') {
		list.sort((a, b) => minPrice(a) - minPrice(b));
	} else if (shopState.sort === 'price-desc') {
		list.sort((a, b) => minPrice(b) - minPrice(a));
	} else if (shopState.sort === 'stock-desc') {
		list.sort((a, b) => b.totalAvailableStock - a.totalAvailableStock);
	}

	if (!list.length) {
		grid.innerHTML = '<div class="empty-state">No clothing items matched your filter. Try clearing your search.</div>';
		return;
	}

	grid.innerHTML = list.map((p, idx) => {
		const selectedVar = p.variants.find(v => v.id === shopState.selectedVariants[p.id]) || p.variants[0];
		if (!selectedVar) return '';
		const stock = selectedVar.availableStock;
		const stockBadge = stock === 0
			? '<span class="stock-pill stock-out">Out of Stock</span>'
			: stock <= 10
				? `<span class="stock-pill stock-low">Only ${stock} left</span>`
				: `<span class="stock-pill stock-ok">${stock} in stock</span>`;

		const price = activePrice(selectedVar);
		const retail = Number(selectedVar.retailPrice);
		const wholesale = Number(selectedVar.wholesalePrice);
		const savePct = retail > 0 ? Math.round(((retail - wholesale) / retail) * 100) : 0;
		const palette = CARD_PALETTES[idx % CARD_PALETTES.length];

		const visualHtml = p.imageUrl
			? `
				<div class="product-visual has-photo" onclick="openProductDetail(${p.id})" title="Click to view clear dress details &amp; zoom">
					<img src="${esc(p.imageUrl)}" alt="${esc(p.name)}" class="product-photo" loading="lazy" />
					<div class="photo-overlay">
						<div class="visual-top">
							<span class="cat-tag">${esc(p.categoryName)}</span>
							${stockBadge}
						</div>
						<div>
							<div class="visual-style">${esc(p.styleCode)} · ${esc(p.season || 'All-Season')}</div>
							<div class="visual-fabric">${esc(p.fabric || 'Premium Apparel Fabric')}</div>
						</div>
					</div>
					<span class="view-zoom-hint">🔍 View &amp; Zoom</span>
				</div>
			`
			: `
				<div class="product-visual" style="background:${palette}" onclick="openProductDetail(${p.id})" title="Click to view dress details">
					<div class="visual-top">
						<span class="cat-tag">${esc(p.categoryName)}</span>
						${stockBadge}
					</div>
					<div>
						<div class="visual-style">${esc(p.styleCode)} · ${esc(p.season || 'All-Season')}</div>
						<div class="visual-fabric">${esc(p.fabric || 'Premium Apparel Fabric')}</div>
					</div>
					<span class="view-zoom-hint">👁️ View Details</span>
				</div>
			`;

		return `
			<article class="product-card">
				${visualHtml}

				<div class="product-body">
					<div>
						<div class="product-brand">${esc(p.brand || 'LoomTrack')}</div>
						<h3 class="product-title" onclick="openProductDetail(${p.id})">${esc(p.name)}</h3>
						<p class="product-desc">${esc(p.description || '')}</p>
					</div>

					<div>
						<div class="variant-section-label">Select Size &amp; Color (${esc(selectedVar.sku)})</div>
						<div class="variant-chips">
							${p.variants.map(v => `
								<button type="button"
									class="variant-chip ${v.id === selectedVar.id ? 'active' : ''} ${v.availableStock === 0 ? 'out' : ''}"
									onclick="selectVariant(${p.id}, ${v.id})">
									${esc(v.size)} · ${esc(v.color)}
								</button>
							`).join('')}
						</div>
					</div>

					<div class="price-block">
						<div>
							<div class="price-main">${money(price)}</div>
							<div class="price-sub">
								${shopState.mode === 'WHOLESALE'
									? `Retail MRP: <s>${money(retail)}</s>`
									: `Wholesale: ${money(wholesale)} (5+ pcs)`}
							</div>
						</div>
						${shopState.mode === 'WHOLESALE' && savePct > 0 ? `<span class="save-badge">Save ${savePct}%</span>` : ''}
					</div>

					${isInternalUser() ? `
						<div class="card-buy-row">
							<button type="button" class="btn btn-outline btn-block" onclick="openProductDetail(${p.id})">👁️ Preview Dress Details</button>
						</div>
					` : `
						<div class="card-buy-row">
							<input type="number" class="qty-input" id="qty-${p.id}" min="1" max="${Math.max(1, stock)}" value="${shopState.mode === 'WHOLESALE' ? Math.min(5, Math.max(1, stock)) : 1}" ${stock === 0 ? 'disabled' : ''} />
							<button type="button" class="btn btn-primary" style="flex:1" ${stock === 0 ? 'disabled' : ''} onclick="addToCart(${p.id}, ${selectedVar.id})">
								${stock === 0 ? 'Sold Out' : 'Add to Bag'}
							</button>
						</div>
					`}
				</div>
			</article>
		`;
	}).join('');
}

function minPrice(product) {
	if (!product.variants.length) return 0;
	return Math.min(...product.variants.map(activePrice));
}

window.selectVariant = function(productId, variantId) {
	shopState.selectedVariants[productId] = variantId;
	renderProducts();
};

function flushPendingCartAdd() {
	if (!shopState.pendingCartAdd || !isClientUser()) {
		shopState.pendingCartAdd = null;
		return;
	}
	const pending = shopState.pendingCartAdd;
	shopState.pendingCartAdd = null;
	window.addToCart(pending.productId, pending.variantId, pending.qty);
}

window.addToCart = function(productId, variantId, overrideQty = null) {
	const qtyInput = document.getElementById(`qty-${productId}`);
	const qty = overrideQty !== null ? overrideQty : Math.max(1, parseInt(qtyInput?.value || '1', 10));

	if (!shopState.user) {
		shopState.pendingCartAdd = { productId, variantId, qty };
		openLoginModal();
		showToast('Please sign in to add items to your bag.', 'error');
		return;
	}
	if (isInternalUser()) {
		showToast('Admin, Manager & Staff accounts are in preview mode and cannot place orders.', 'error');
		return;
	}
	const product = shopState.products.find(p => p.id === productId);
	const variant = product?.variants.find(v => v.id === variantId);
	if (!product || !variant) return;

	const existing = shopState.cart.find(item => item.variantId === variantId);
	const newQty = (existing ? existing.quantity : 0) + qty;
	if (newQty > variant.availableStock) {
		showToast(`Only ${variant.availableStock} pcs available for ${variant.sku}`, 'error');
		return;
	}

	if (existing) {
		existing.quantity = newQty;
	} else {
		shopState.cart.push({
			variantId: variant.id,
			sku: variant.sku,
			productName: product.name,
			imageUrl: product.imageUrl || null,
			size: variant.size,
			color: variant.color,
			retailPrice: Number(variant.retailPrice),
			wholesalePrice: Number(variant.wholesalePrice),
			maxStock: variant.availableStock,
			quantity: qty
		});
	}

	renderCart();
	showBigBagDropAnimation(product, variant, qty);
	showAddToBagToast(product.name, `${variant.size} / ${variant.color}`, qty);
};

function renderCart() {
	const totalItems = shopState.cart.reduce((sum, i) => sum + i.quantity, 0);
	document.getElementById('cart-count').textContent = totalItems;

	const itemsBox = document.getElementById('cart-items');
	const summaryBox = document.getElementById('cart-summary');
	const formBox = document.getElementById('checkout-form');

	if (!shopState.cart.length) {
		itemsBox.innerHTML = '<div style="text-align:center;color:var(--muted);padding:26px 10px">Your shopping bag is empty. Add garments from the catalog to order.</div>';
		summaryBox.classList.add('hidden');
		formBox.classList.add('hidden');
		return;
	}

	summaryBox.classList.remove('hidden');
	formBox.classList.remove('hidden');

	let subtotal = 0;
	itemsBox.innerHTML = shopState.cart.map(item => {
		const unit = shopState.mode === 'WHOLESALE' ? item.wholesalePrice : item.retailPrice;
		const line = unit * item.quantity;
		subtotal += line;
		return `
			<div class="cart-item">
				<div style="display:flex;align-items:center;gap:10px;min-width:0">
					${item.imageUrl ? `<img src="${esc(item.imageUrl)}" alt="${esc(item.productName)}" class="cart-thumb" />` : ''}
					<div>
						<div class="cart-item-title">${esc(item.productName)}</div>
						<div class="cart-item-meta">${esc(item.sku)} · ${esc(item.size)} / ${esc(item.color)} · ${money(unit)}</div>
					</div>
				</div>
				<div class="cart-qty-ctrl">
					<button type="button" class="qty-btn" onclick="updateCartQty(${item.variantId}, -1)">−</button>
					<strong style="min-width:22px;text-align:center">${item.quantity}</strong>
					<button type="button" class="qty-btn" onclick="updateCartQty(${item.variantId}, 1)">+</button>
					<button type="button" class="qty-btn" style="color:var(--rose)" onclick="removeCartItem(${item.variantId})">&times;</button>
				</div>
			</div>
		`;
	}).join('');

	const vat = subtotal * 0.05;
	const grand = subtotal + vat;
	document.getElementById('sum-subtotal').textContent = money(subtotal);
	document.getElementById('sum-vat').textContent = money(vat);
	document.getElementById('sum-total').textContent = money(grand);
}

window.updateCartQty = function(variantId, delta) {
	const item = shopState.cart.find(i => i.variantId === variantId);
	if (!item) return;
	const next = item.quantity + delta;
	if (next <= 0) {
		shopState.cart = shopState.cart.filter(i => i.variantId !== variantId);
	} else if (next > item.maxStock) {
		showToast(`Max available stock is ${item.maxStock}`, 'error');
		return;
	} else {
		item.quantity = next;
	}
	renderCart();
};

window.removeCartItem = function(variantId) {
	shopState.cart = shopState.cart.filter(i => i.variantId !== variantId);
	renderCart();
};

/* Drawer Controls & Dynamic Online Payment */
async function fetchPaymentAccounts() {
	try {
		const res = await fetch('/api/storefront/payment-accounts');
		if (res.ok) {
			shopState.paymentAccounts = await res.json();
			renderOnlinePaymentSection();
		}
	} catch (_) {}
}

function getFilteredPaymentAccounts() {
	if (shopState.onlineTab === 'BANK') {
		return shopState.paymentAccounts.filter(a => a.accountType === 'BANK');
	}
	return shopState.paymentAccounts.filter(a => a.accountType === 'MFS' || a.accountType === 'MERCHANT');
}

function renderOnlinePaymentSection() {
	const panel = document.getElementById('online-payment-panel');
	const merchantSec = document.getElementById('merchant-pay-section');
	const cardSec = document.getElementById('card-pay-section');
	if (!panel) return;

	const isOnline = shopState.payMode === 'ONLINE';
	panel.classList.toggle('hidden', !isOnline);

	document.querySelectorAll('.pay-mode-card').forEach(btn => {
		btn.classList.toggle('active', btn.dataset.payMode === shopState.payMode);
	});
	document.querySelectorAll('.sub-tab').forEach(btn => {
		btn.classList.toggle('active', btn.dataset.onlineTab === shopState.onlineTab);
	});

	if (!isOnline) return;

	const isCard = shopState.onlineTab === 'CARD';
	merchantSec.classList.toggle('hidden', isCard);
	cardSec.classList.toggle('hidden', !isCard);

	if (isCard) return;

	const list = getFilteredPaymentAccounts();
	const listBox = document.getElementById('merchant-account-list');
	const detailBox = document.getElementById('merchant-account-detail');

	if (!list.length) {
		shopState.selectedPaymentAccountId = null;
		listBox.innerHTML = `<div style="font-size:12px;color:var(--muted)">No active ${shopState.onlineTab === 'BANK' ? 'Bank' : 'MFS / Merchant'} accounts configured in Admin Panel yet.</div>`;
		detailBox.classList.add('hidden');
		return;
	}

	if (!list.some(a => a.id === shopState.selectedPaymentAccountId)) {
		shopState.selectedPaymentAccountId = list[0].id;
	}

	listBox.innerHTML = list.map(a => `
		<button type="button" class="merchant-chip ${a.id === shopState.selectedPaymentAccountId ? 'active' : ''}" onclick="selectMerchantAccount(${a.id})">
			${esc(a.providerName)}
		</button>
	`).join('');

	const selected = list.find(a => a.id === shopState.selectedPaymentAccountId);
	if (selected) {
		detailBox.classList.remove('hidden');
		detailBox.innerHTML = `
			<div style="display:flex;justify-content:space-between;align-items:center">
				<strong>${esc(selected.providerName)}</strong>
				<span style="font-size:11px;color:var(--accent);font-weight:700">${esc(selected.accountType)}</span>
			</div>
			<div style="color:var(--muted)">Account Name: <strong style="color:var(--ink)">${esc(selected.accountName)}</strong></div>
			<div class="merchant-number-row">
				<code>${esc(selected.accountNumber)}</code>
				<button type="button" class="copy-mini-btn" onclick="copyMerchantNumber('${esc(selected.accountNumber)}')">Copy</button>
			</div>
			${selected.branchOrRouting ? `<div style="color:var(--muted);font-size:11.5px">${esc(selected.branchOrRouting)}</div>` : ''}
			${selected.instructions ? `<div style="color:#334155;font-size:11.5px;margin-top:2px">ℹ️ ${esc(selected.instructions)}</div>` : ''}
		`;
	}
}

window.selectMerchantAccount = function(id) {
	shopState.selectedPaymentAccountId = id;
	renderOnlinePaymentSection();
};

window.copyMerchantNumber = function(num) {
	if (navigator.clipboard) {
		navigator.clipboard.writeText(num).then(() => showToast(`Copied ${num}`));
	} else {
		showToast(`Account No: ${num}`);
	}
};

document.querySelectorAll('.pay-mode-card').forEach(btn => {
	btn.addEventListener('click', () => {
		shopState.payMode = btn.dataset.payMode;
		renderOnlinePaymentSection();
	});
});

document.querySelectorAll('.sub-tab').forEach(btn => {
	btn.addEventListener('click', () => {
		shopState.onlineTab = btn.dataset.onlineTab;
		renderOnlinePaymentSection();
	});
});

// Auto-format Card Number (XXXX XXXX XXXX XXXX) & Expiry (MM/YY)
document.getElementById('co-card-number').addEventListener('input', (e) => {
	const digits = e.target.value.replace(/\D/g, '').substring(0, 19);
	e.target.value = digits.replace(/(.{4})/g, '$1 ').trim();
});
document.getElementById('co-card-expiry').addEventListener('input', (e) => {
	let digits = e.target.value.replace(/\D/g, '').substring(0, 4);
	if (digits.length > 2) digits = digits.substring(0, 2) + '/' + digits.substring(2);
	e.target.value = digits;
});

function openCart() {
	if (!isClientUser()) {
		if (!shopState.user) openLoginModal();
		return;
	}
	renderCart();
	prefillCheckoutFromUser();
	fetchPaymentAccounts();
	renderOnlinePaymentSection();
	document.getElementById('cart-backdrop').classList.remove('hidden');
}

function closeCart() {
	document.getElementById('cart-backdrop').classList.add('hidden');
}

document.getElementById('btn-open-cart').addEventListener('click', openCart);
document.getElementById('btn-close-cart').addEventListener('click', closeCart);
document.getElementById('cart-backdrop').addEventListener('click', (e) => {
	if (e.target.id === 'cart-backdrop') closeCart();
});

/* Checkout Submit */
document.getElementById('checkout-form').addEventListener('submit', async (e) => {
	e.preventDefault();
	const errEl = document.getElementById('checkout-error');
	errEl.classList.add('hidden');

	const fd = Object.fromEntries(new FormData(e.target));
	let paymentMethod = 'CASH';
	let paymentAccountId = null;
	let transactionId = null;
	let cardHolderName = null;
	let cardNumber = null;
	let cardExpiry = null;
	let cardCvc = null;

	if (shopState.payMode === 'ONLINE') {
		if (shopState.onlineTab === 'CARD') {
			paymentMethod = 'CARD';
			cardHolderName = (fd.cardHolderName || '').trim();
			cardNumber = (fd.cardNumber || '').trim();
			cardExpiry = (fd.cardExpiry || '').trim();
			cardCvc = (fd.cardCvc || '').trim();
			if (!cardHolderName || !cardNumber || !cardExpiry || !cardCvc) {
				errEl.textContent = 'Please fill in Cardholder Name, Card Number, Expiry Date (MM/YY), and CVC.';
				errEl.classList.remove('hidden');
				return;
			}
		} else {
			paymentMethod = shopState.onlineTab === 'BANK' ? 'BANK_TRANSFER' : 'MOBILE_BANKING';
			paymentAccountId = shopState.selectedPaymentAccountId;
			transactionId = (fd.transactionId || '').trim();
			if (!paymentAccountId) {
				errEl.textContent = 'Please select an active merchant / bank account.';
				errEl.classList.remove('hidden');
				return;
			}
			if (transactionId.length < 4) {
				errEl.textContent = 'Please enter your Transaction ID (TrxID) after paying to the merchant account.';
				errEl.classList.remove('hidden');
				return;
			}
		}
	}

	const payload = {
		customerName: fd.customerName,
		phone: fd.phone,
		email: fd.email || null,
		address: fd.address,
		channel: shopState.mode,
		paymentMethod,
		paymentAccountId,
		transactionId,
		cardHolderName,
		cardNumber,
		cardExpiry,
		cardCvc,
		notes: fd.notes || null,
		items: shopState.cart.map(i => ({ variantId: i.variantId, quantity: i.quantity }))
	};

	const btn = document.getElementById('btn-place-order');
	btn.disabled = true;
	btn.textContent = 'Placing Order...';

	try {
		const res = await fetch('/api/storefront/orders', {
			method: 'POST',
			headers: { 'Content-Type': 'application/json' },
			body: JSON.stringify(payload)
		});
		const data = await res.json();
		if (!res.ok) throw new Error(data.message || 'Could not place order.');

		shopState.lastOrder = { invoiceNumber: data.invoiceNumber, phone: fd.phone };
		shopState.cart = [];
		shopState.payMode = 'CASH';
		e.target.reset();
		renderOnlinePaymentSection();
		renderCart();
		closeCart();
		await fetchCatalog();
		showOrderReceiptModal(data, 'Order Confirmed!');
		showToast(`Order ${data.invoiceNumber} placed successfully!`);
	} catch (err) {
		errEl.textContent = err.message;
		errEl.classList.remove('hidden');
	} finally {
		btn.disabled = false;
		btn.textContent = 'Place Order & Generate Invoice';
	}
});

/* Modal, Quick-View Detail & Zoom Lightbox */
function openShopModal(title, html, { wide = false } = {}) {
	document.getElementById('shop-modal-card').classList.toggle('wide', wide);
	document.getElementById('shop-modal-title').textContent = title;
	document.getElementById('shop-modal-body').innerHTML = html;
	document.getElementById('shop-modal-backdrop').classList.remove('hidden');
}

function closeShopModal() {
	document.getElementById('shop-modal-backdrop').classList.add('hidden');
	document.getElementById('shop-modal-card').classList.remove('wide');
}

document.getElementById('shop-modal-close').addEventListener('click', closeShopModal);
document.getElementById('shop-modal-backdrop').addEventListener('click', (e) => {
	if (e.target.id === 'shop-modal-backdrop') closeShopModal();
});

function attachZoomBehavior(stageEl, imgEl, labelEl, { minZoom = 1, maxZoom = 3.5 } = {}) {
	let scale = 1;
	let originX = 50;
	let originY = 50;

	function apply() {
		imgEl.style.transformOrigin = `${originX}% ${originY}%`;
		imgEl.style.transform = `scale(${scale})`;
		stageEl.classList.toggle('zoomed', scale > 1);
		if (labelEl) labelEl.textContent = `${Math.round(scale * 100)}%`;
	}

	function setZoom(next, clientX, clientY) {
		scale = Math.min(maxZoom, Math.max(minZoom, Math.round(next * 100) / 100));
		if (scale === 1) {
			originX = 50;
			originY = 50;
		} else if (clientX !== undefined && clientY !== undefined) {
			const rect = stageEl.getBoundingClientRect();
			originX = Math.min(100, Math.max(0, ((clientX - rect.left) / rect.width) * 100));
			originY = Math.min(100, Math.max(0, ((clientY - rect.top) / rect.height) * 100));
		}
		apply();
	}

	stageEl.addEventListener('click', (e) => {
		if (scale > 1) setZoom(1);
		else setZoom(2.2, e.clientX, e.clientY);
	});

	stageEl.addEventListener('mousemove', (e) => {
		if (scale <= 1) return;
		const rect = stageEl.getBoundingClientRect();
		originX = Math.min(100, Math.max(0, ((e.clientX - rect.left) / rect.width) * 100));
		originY = Math.min(100, Math.max(0, ((e.clientY - rect.top) / rect.height) * 100));
		apply();
	});

	stageEl.addEventListener('wheel', (e) => {
		e.preventDefault();
		const delta = e.deltaY < 0 ? 0.35 : -0.35;
		setZoom(scale + delta, e.clientX, e.clientY);
	}, { passive: false });

	apply();
	return {
		zoomIn: () => setZoom(scale + 0.5),
		zoomOut: () => setZoom(scale - 0.5),
		reset: () => setZoom(1)
	};
}

let activeLightboxController = null;

window.openFullscreenLightbox = function(imageUrl, caption) {
	if (!imageUrl) return;
	const box = document.getElementById('zoom-lightbox');
	const stage = document.getElementById('lightbox-stage');
	const img = document.getElementById('lightbox-img');
	const label = document.getElementById('lb-zoom-label');

	// Clone stage to clear any prior listeners cleanly
	const freshStage = stage.cloneNode(true);
	stage.parentNode.replaceChild(freshStage, stage);
	const freshImg = freshStage.querySelector('#lightbox-img');
	freshImg.src = imageUrl;
	document.getElementById('lightbox-caption').textContent = caption || 'Dress Preview';

	activeLightboxController = attachZoomBehavior(freshStage, freshImg, label, { minZoom: 1, maxZoom: 4 });
	box.classList.remove('hidden');
};

function closeFullscreenLightbox() {
	document.getElementById('zoom-lightbox').classList.add('hidden');
	activeLightboxController = null;
}

document.getElementById('lb-zoom-in').addEventListener('click', () => activeLightboxController?.zoomIn());
document.getElementById('lb-zoom-out').addEventListener('click', () => activeLightboxController?.zoomOut());
document.getElementById('lb-zoom-reset').addEventListener('click', () => activeLightboxController?.reset());
document.getElementById('lb-close').addEventListener('click', closeFullscreenLightbox);

document.addEventListener('keydown', (e) => {
	if (e.key !== 'Escape') return;
	if (!document.getElementById('zoom-lightbox').classList.contains('hidden')) {
		closeFullscreenLightbox();
	} else if (!document.getElementById('shop-modal-backdrop').classList.contains('hidden')) {
		closeShopModal();
	}
});

window.openProductDetail = function(productId) {
	const p = shopState.products.find(x => x.id === productId);
	if (!p || !p.variants.length) return;
	const selectedVar = p.variants.find(v => v.id === shopState.selectedVariants[p.id]) || p.variants[0];
	const stock = selectedVar.availableStock;
	const stockBadge = stock === 0
		? '<span class="stock-pill stock-out">Out of Stock</span>'
		: stock <= 10
			? `<span class="stock-pill stock-low">Only ${stock} left</span>`
			: `<span class="stock-pill stock-ok">${stock} in stock</span>`;

	const price = activePrice(selectedVar);
	const retail = Number(selectedVar.retailPrice);
	const wholesale = Number(selectedVar.wholesalePrice);
	const savePct = retail > 0 ? Math.round(((retail - wholesale) / retail) * 100) : 0;
	const palette = CARD_PALETTES[p.id % CARD_PALETTES.length];

	const mediaHtml = p.imageUrl
		? `
			<div>
				<div class="zoom-stage" id="detail-zoom-stage" title="Click or scroll to zoom">
					<img src="${esc(p.imageUrl)}" alt="${esc(p.name)}" class="zoom-img" id="detail-zoom-img" />
				</div>
				<div class="zoom-toolbar">
					<div class="zoom-btn-group">
						<button type="button" class="zoom-btn" id="detail-zoom-out">&minus;</button>
						<span class="zoom-level-text" id="detail-zoom-label">100%</span>
						<button type="button" class="zoom-btn" id="detail-zoom-in">+</button>
						<button type="button" class="zoom-btn" id="detail-zoom-reset">Reset</button>
					</div>
					<button type="button" class="zoom-btn" onclick="openFullscreenLightbox('${esc(p.imageUrl)}', '${esc(p.name)} (${esc(p.styleCode)})')">⛶ Fullscreen Zoom</button>
				</div>
				<div class="zoom-tip">Click photo or scroll mouse wheel to zoom · Move mouse to inspect fabric details</div>
			</div>
		`
		: `
			<div class="zoom-stage" style="cursor:default">
				<div class="zoom-placeholder" style="background:${palette}">
					<div style="font-size:44px">👕</div>
					<strong>${esc(p.name)}</strong>
					<div style="font-size:12px;opacity:0.85">${esc(p.styleCode)} · ${esc(p.fabric || 'Premium Apparel')}</div>
					<div style="font-size:11px;opacity:0.75">No dress photo uploaded yet</div>
				</div>
			</div>
		`;

	openShopModal(`${p.name}`, `
		<div class="detail-grid">
			${mediaHtml}
			<div class="detail-info">
				<div style="display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap">
					<span class="cat-tag" style="background:#eef2ff;color:var(--accent-dark)">${esc(p.categoryName)}</span>
					${stockBadge}
				</div>
				<div>
					<div class="product-brand">${esc(p.brand || 'LoomTrack')} · ${esc(p.styleCode)}</div>
					<h2 style="font-size:22px;line-height:1.25;margin-top:4px">${esc(p.name)}</h2>
				</div>
				<p style="font-size:13px;color:var(--muted)">${esc(p.description || 'Crafted apparel with live warehouse availability.')}</p>

				<div class="detail-specs">
					<div class="spec-item"><span>Fabric</span><strong>${esc(p.fabric || 'Standard Apparel')}</strong></div>
					<div class="spec-item"><span>Season</span><strong>${esc(p.season || 'All-Season')}</strong></div>
					<div class="spec-item"><span>Selected SKU</span><strong>${esc(selectedVar.sku)}</strong></div>
					<div class="spec-item"><span>Available Stock</span><strong>${stock} pcs</strong></div>
				</div>

				<div>
					<div class="variant-section-label">Select Size &amp; Color</div>
					<div class="variant-chips">
						${p.variants.map(v => `
							<button type="button"
								class="variant-chip ${v.id === selectedVar.id ? 'active' : ''} ${v.availableStock === 0 ? 'out' : ''}"
								onclick="selectVariantInDetail(${p.id}, ${v.id})">
								${esc(v.size)} · ${esc(v.color)}
							</button>
						`).join('')}
					</div>
				</div>

				<div class="price-block">
					<div>
						<div class="price-main" style="font-size:24px">${money(price)}</div>
						<div class="price-sub">
							${shopState.mode === 'WHOLESALE'
								? `Retail MRP: <s>${money(retail)}</s>`
								: `Wholesale Price: ${money(wholesale)} (5+ pcs)`}
						</div>
					</div>
					${shopState.mode === 'WHOLESALE' && savePct > 0 ? `<span class="save-badge">Save ${savePct}%</span>` : ''}
				</div>

				${isInternalUser() ? `
					<div style="padding:10px 12px;border-radius:10px;background:#f3e8ff;color:#5b21b6;font-size:12.5px;font-weight:600">
						👁️ Preview Mode — Ordering is disabled for Admin, Manager &amp; Staff accounts.
					</div>
				` : `
					<div class="card-buy-row">
						<input type="number" class="qty-input" id="detail-qty-${p.id}" min="1" max="${Math.max(1, stock)}" value="${shopState.mode === 'WHOLESALE' ? Math.min(5, Math.max(1, stock)) : 1}" ${stock === 0 ? 'disabled' : ''} />
						<button type="button" class="btn btn-primary" style="flex:1" ${stock === 0 ? 'disabled' : ''} onclick="addToCartFromDetail(${p.id}, ${selectedVar.id})">
							${stock === 0 ? 'Sold Out' : 'Add to Bag'}
						</button>
					</div>
				`}
			</div>
		</div>
	`, { wide: true });

	if (p.imageUrl) {
		const stage = document.getElementById('detail-zoom-stage');
		const img = document.getElementById('detail-zoom-img');
		const label = document.getElementById('detail-zoom-label');
		const ctrl = attachZoomBehavior(stage, img, label, { minZoom: 1, maxZoom: 3.5 });
		document.getElementById('detail-zoom-in').addEventListener('click', ctrl.zoomIn);
		document.getElementById('detail-zoom-out').addEventListener('click', ctrl.zoomOut);
		document.getElementById('detail-zoom-reset').addEventListener('click', ctrl.reset);
	}
};

window.selectVariantInDetail = function(productId, variantId) {
	shopState.selectedVariants[productId] = variantId;
	renderProducts();
	openProductDetail(productId);
};

window.addToCartFromDetail = function(productId, variantId) {
	const detailQty = document.getElementById(`detail-qty-${productId}`);
	const cardQty = document.getElementById(`qty-${productId}`);
	if (detailQty && cardQty) {
		cardQty.value = detailQty.value;
	}
	window.addToCart(productId, variantId);
};

function renderReceiptHtml(order) {
	const statusClass = order.status === 'CANCELLED' ? 'danger' : '';
	const payClass = order.paymentStatus === 'PAID' ? '' : 'warn';
	return `
		<div class="receipt-box" id="client-receipt">
			<div style="display:flex;justify-content:space-between;align-items:flex-start;gap:12px;margin-bottom:12px">
				<div>
					<h4 style="font-size:17px">LoomTrack Studio</h4>
					<div style="font-size:12px;color:var(--muted)">Invoice: <strong>${esc(order.invoiceNumber)}</strong> · Date: ${esc(order.orderDate)}</div>
				</div>
				<div style="text-align:right">
					<span class="status-badge ${statusClass}">${esc(order.status)}</span>
					<span class="status-badge ${payClass}" style="margin-left:4px">${esc(order.paymentStatus)}</span>
				</div>
			</div>
			<div style="font-size:12px;color:var(--muted);margin-bottom:10px">
				<strong style="color:var(--ink)">${esc(order.customerName)}</strong> (${esc(order.channel)}) · ${esc(order.customerPhone || '')}<br/>
				${esc(order.customerAddress || '')}
				${order.paymentProvider || order.transactionId ? `
					<div style="margin-top:6px;padding:6px 8px;background:#f8fafc;border:1px solid var(--border);border-radius:6px;color:var(--ink)">
						<strong>Payment:</strong> ${esc(order.paymentProvider || order.paymentMethod)}
						${order.merchantAccountNumber ? ` (${esc(order.merchantAccountNumber)})` : ''}
						${order.transactionId ? ` · <strong>TrxID:</strong> <code>${esc(order.transactionId)}</code>` : ''}
					</div>
				` : ''}
			</div>
			<table class="receipt-table">
				<thead><tr><th>Item</th><th class="num">Qty</th><th class="num">Price</th><th class="num">Total</th></tr></thead>
				<tbody>
					${order.items.map(i => `
						<tr>
							<td>${esc(i.productName)} <span style="color:var(--muted)">(${esc(i.size)}/${esc(i.color)})</span></td>
							<td class="num">${i.quantity}</td>
							<td class="num">${money(i.unitPrice)}</td>
							<td class="num">${money(i.lineTotal)}</td>
						</tr>
					`).join('')}
				</tbody>
			</table>
			<div style="display:flex;flex-direction:column;gap:4px;font-size:13px;max-width:240px;margin-left:auto">
				<div style="display:flex;justify-content:space-between"><span>Subtotal</span><span>${money(order.subtotal)}</span></div>
				<div style="display:flex;justify-content:space-between"><span>Discount</span><span>-${money(order.discountAmount)}</span></div>
				<div style="display:flex;justify-content:space-between"><span>VAT</span><span>${money(order.taxAmount)}</span></div>
				<div style="display:flex;justify-content:space-between;font-weight:800;font-size:15px;border-top:2px solid var(--ink);padding-top:6px;margin-top:4px">
					<span>Total</span><span>${money(order.totalAmount)}</span>
				</div>
			</div>
		</div>
	`;
}

function showOrderReceiptModal(order, title) {
	openShopModal(title, `
		${renderReceiptHtml(order)}
		<div style="display:flex;justify-content:flex-end;gap:10px;margin-top:16px">
			<button type="button" class="btn btn-outline" onclick="closeShopModal()">Continue Shopping</button>
			<button type="button" class="btn btn-primary" onclick="window.print()">Print Receipt</button>
		</div>
	`);
}

function openTrackModal() {
	const defaultInv = shopState.lastOrder?.invoiceNumber || '';
	const defaultPhone = shopState.lastOrder?.phone || '';
	openShopModal('Track Your Order', `
		<form id="track-form" style="display:flex;flex-direction:column;gap:12px">
			<p style="font-size:13px;color:var(--muted)">Enter your Invoice Number and Phone Number to view live order &amp; payment status.</p>
			<div class="form-grid">
				<div class="field">
					<label>Invoice Number *</label>
					<input name="invoiceNumber" placeholder="e.g. INV-2026-0001" value="${esc(defaultInv)}" required />
				</div>
				<div class="field">
					<label>Phone Number *</label>
					<input name="phone" placeholder="+880 1712-334455" value="${esc(defaultPhone)}" required />
				</div>
			</div>
			<div id="track-error" class="alert-error hidden"></div>
			<button type="submit" class="btn btn-primary">Track Order</button>
		</form>
		<div id="track-result" style="margin-top:16px"></div>
	`);

	document.getElementById('track-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		const errEl = document.getElementById('track-error');
		const resBox = document.getElementById('track-result');
		errEl.classList.add('hidden');
		resBox.innerHTML = '';

		const fd = Object.fromEntries(new FormData(e.target));
		try {
			const qs = new URLSearchParams({ invoiceNumber: fd.invoiceNumber, phone: fd.phone });
			const res = await fetch(`/api/storefront/orders/track?${qs}`);
			const data = await res.json();
			if (!res.ok) throw new Error(data.message || 'Order not found.');
			resBox.innerHTML = `
				${renderReceiptHtml(data)}
				<div style="text-align:right;margin-top:12px">
					<button type="button" class="btn btn-outline" onclick="window.print()">Print Invoice</button>
				</div>
			`;
		} catch (err) {
			errEl.textContent = err.message;
			errEl.classList.remove('hidden');
		}
	});
}

/* Events */
document.querySelectorAll('.mode-btn').forEach(btn => {
	btn.addEventListener('click', () => setMode(btn.dataset.mode));
});
document.getElementById('btn-hero-wholesale').addEventListener('click', () => {
	setMode(shopState.mode === 'WHOLESALE' ? 'RETAIL' : 'WHOLESALE');
});
document.getElementById('shop-search').addEventListener('input', (e) => {
	shopState.search = e.target.value;
	renderProducts();
});
document.getElementById('sort-select').addEventListener('change', (e) => {
	shopState.sort = e.target.value;
	renderProducts();
});
document.getElementById('btn-open-track').addEventListener('click', openTrackModal);
document.getElementById('footer-track-btn').addEventListener('click', openTrackModal);
document.getElementById('btn-open-login').addEventListener('click', openLoginModal);
document.getElementById('btn-open-register').addEventListener('click', openRegisterModal);
document.getElementById('footer-login-btn').addEventListener('click', openLoginModal);
document.getElementById('btn-my-orders').addEventListener('click', openMyOrdersModal);
document.getElementById('btn-home-logout').addEventListener('click', async () => {
	try {
		await fetch('/api/auth/logout', { method: 'POST', credentials: 'same-origin' });
	} catch (_) {}
	shopState.user = null;
	shopState.cart = [];
	renderCart();
	updateAuthHeader();
	renderProducts();
	showToast('Signed out successfully');
});

/* Boot */
checkCurrentUser();
fetchCatalog().catch(err => {
	document.getElementById('product-grid').innerHTML = `<div class="empty-state">${esc(err.message)}</div>`;
});

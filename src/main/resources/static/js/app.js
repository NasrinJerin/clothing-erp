const state = {
	user: null,
	page: 'dashboard',
	categories: [],
	products: [],
	inventory: [],
	movements: [],
	suppliers: [],
	purchaseOrders: [],
	customers: [],
	salesOrders: [],
	paymentAccounts: [],
	users: [],
	lowStockOnly: false,
	productSearch: '',
	productCategoryFilter: '',
	salesSearch: '',
	salesStatusFilter: '',
	salesPaymentFilter: '',
	pricingRule: { wholesaleMarkupPercent: 50, retailMarkupPercent: 100 }
};

const BDT = new Intl.NumberFormat('en-BD', {
	style: 'currency',
	currency: 'BDT',
	maximumFractionDigits: 2
});

function money(v) {
	return BDT.format(Number(v || 0));
}

function esc(str) {
	if (str === null || str === undefined) return '';
	return String(str)
		.replace(/&/g, '&amp;')
		.replace(/</g, '&lt;')
		.replace(/>/g, '&gt;')
		.replace(/"/g, '&quot;');
}

function toast(message, type = 'success') {
	const box = document.getElementById('toast-container');
	const el = document.createElement('div');
	el.className = `toast ${type}`;
	el.textContent = message;
	box.appendChild(el);
	setTimeout(() => el.remove(), 3500);
}

async function api(url, options = {}) {
	const headers = { 'Content-Type': 'application/json', ...(options.headers || {}) };
	const res = await fetch(url, { credentials: 'same-origin', ...options, headers });
	if (res.status === 401 && url !== '/api/auth/login' && url !== '/api/auth/me') {
		showLogin();
		throw new Error('Session expired. Please sign in again.');
	}
	const text = await res.text();
	const data = text ? JSON.parse(text) : null;
	if (!res.ok) {
		throw new Error((data && data.message) || `Request failed (${res.status})`);
	}
	return data;
}

async function uploadMultipart(url, file) {
	const formData = new FormData();
	formData.append('file', file);
	const res = await fetch(url, {
		method: 'POST',
		credentials: 'same-origin',
		body: formData
	});
	if (res.status === 401) {
		showLogin();
		throw new Error('Session expired. Please sign in again.');
	}
	const text = await res.text();
	const data = text ? JSON.parse(text) : null;
	if (!res.ok) {
		throw new Error((data && data.message) || `Upload failed (${res.status})`);
	}
	return data;
}

function canManage() {
	return state.user && (state.user.role === 'ADMIN' || state.user.role === 'MANAGER');
}

function isAdmin() {
	return state.user && state.user.role === 'ADMIN';
}

/* Modal Helpers */
function openModal(title, html) {
	document.getElementById('modal-title').textContent = title;
	document.getElementById('modal-body').innerHTML = html;
	document.getElementById('modal-backdrop').classList.remove('hidden');
}

function closeModal() {
	document.getElementById('modal-backdrop').classList.add('hidden');
	document.getElementById('modal-body').innerHTML = '';
}

document.getElementById('modal-close').addEventListener('click', closeModal);
document.getElementById('modal-backdrop').addEventListener('click', (e) => {
	if (e.target.id === 'modal-backdrop') closeModal();
});

/* Auth Flow */
function hideBootLoader() {
	const loader = document.getElementById('auth-loader');
	if (loader) loader.classList.add('hidden');
}

function showLogin() {
	hideBootLoader();
	state.user = null;
	closeModal();
	if (window.location.hash) {
		window.history.replaceState(null, '', window.location.pathname);
	}
	document.getElementById('app-shell').classList.add('hidden');
	document.getElementById('login-view').classList.remove('hidden');
}

function showApp(user, fromLogin = false) {
	if (user.role === 'CLIENT') {
		window.location.href = '/';
		return;
	}
	hideBootLoader();
	state.user = user;
	document.getElementById('login-view').classList.add('hidden');
	document.getElementById('app-shell').classList.remove('hidden');
	document.getElementById('user-fullname').textContent = user.fullName;
	document.getElementById('user-role-badge').textContent = user.role;
	document.getElementById('user-avatar').textContent = (user.fullName || 'U').charAt(0).toUpperCase();

	document.querySelectorAll('.admin-only').forEach(el => {
		el.classList.toggle('hidden', !isAdmin());
	});

	const initialPage = getPageFromHash();
	const targetHash = `#${initialPage}`;
	if (fromLogin) {
		window.history.pushState({ page: initialPage }, '', targetHash);
	} else {
		window.history.replaceState({ page: initialPage }, '', targetHash);
	}
	navigateTo(initialPage, { updateHistory: false });
}

document.getElementById('erp-forgot-btn').addEventListener('click', openErpForgotPasswordModal);

function openErpForgotPasswordModal() {
	openModal('Reset Your Password', `
		<form id="erp-forgot-step1" class="form-stack">
			<p style="font-size:13px;color:var(--text-muted)">
				Enter your <strong>Username</strong> or <strong>Email</strong> to generate a 6-digit password reset code.
			</p>
			<div class="field">
				<label>Username or Email *</label>
				<input name="identifier" id="erp-fp-id" placeholder="Enter your username or email" required />
			</div>
			<div id="erp-fp-error" class="alert alert-danger hidden"></div>
			<button type="submit" class="btn btn-primary btn-block" id="erp-fp-send-btn">Get Reset Code</button>
		</form>
		<div id="erp-fp-code-box" class="reset-code-box hidden"></div>
		<form id="erp-forgot-step2" class="form-stack hidden" style="margin-top:14px">
			<div class="field">
				<label>6-Digit Reset Code *</label>
				<input name="resetCode" id="erp-fp-code" placeholder="Enter 6-digit code" required maxlength="6" />
			</div>
			<div class="field">
				<label>New Password (min 6 characters) *</label>
				<input name="newPassword" id="erp-fp-newpass" type="password" minlength="6" required />
			</div>
			<div class="field">
				<label>Confirm New Password *</label>
				<input name="confirmPassword" id="erp-fp-confirmpass" type="password" minlength="6" required />
			</div>
			<div id="erp-fp-error2" class="alert alert-danger hidden"></div>
			<button type="submit" class="btn btn-primary btn-block" id="erp-fp-reset-btn">Reset Password</button>
		</form>
	`);

	let currentIdentifier = '';
	document.getElementById('erp-forgot-step1').addEventListener('submit', async (e) => {
		e.preventDefault();
		const errEl = document.getElementById('erp-fp-error');
		errEl.classList.add('hidden');
		currentIdentifier = document.getElementById('erp-fp-id').value.trim();
		try {
			const res = await api('/api/auth/forgot-password', {
				method: 'POST',
				body: JSON.stringify({ identifier: currentIdentifier })
			});
			const box = document.getElementById('erp-fp-code-box');
			box.innerHTML = `<strong>Reset Code Generated:</strong> <code>${esc(res.resetCode)}</code><div style="font-size:11.5px;margin-top:4px">${esc(res.message)}</div>`;
			box.classList.remove('hidden');
			document.getElementById('erp-fp-code').value = res.resetCode;
			document.getElementById('erp-forgot-step2').classList.remove('hidden');
		} catch (err) {
			errEl.textContent = err.message;
			errEl.classList.remove('hidden');
		}
	});

	document.getElementById('erp-forgot-step2').addEventListener('submit', async (e) => {
		e.preventDefault();
		const errEl = document.getElementById('erp-fp-error2');
		errEl.classList.add('hidden');
		const np = document.getElementById('erp-fp-newpass').value;
		const cp = document.getElementById('erp-fp-confirmpass').value;
		if (np !== cp) {
			errEl.textContent = 'Passwords do not match.';
			errEl.classList.remove('hidden');
			return;
		}
		try {
			await api('/api/auth/reset-password', {
				method: 'POST',
				body: JSON.stringify({
					identifier: currentIdentifier,
					resetCode: document.getElementById('erp-fp-code').value.trim(),
					newPassword: np
				})
			});
			toast('Password reset successfully! Please sign in with your new password.');
			closeModal();
		} catch (err) {
			errEl.textContent = err.message;
			errEl.classList.remove('hidden');
		}
	});
}

document.getElementById('login-form').addEventListener('submit', async (e) => {
	e.preventDefault();
	const errEl = document.getElementById('login-error');
	errEl.classList.add('hidden');
	try {
		const user = await api('/api/auth/login', {
			method: 'POST',
			body: JSON.stringify({
				username: document.getElementById('login-username').value,
				password: document.getElementById('login-password').value
			})
		});
		if (user.role === 'CLIENT') {
			window.location.href = '/';
			return;
		}
		toast(`Welcome back, ${user.fullName}!`);
		showApp(user, true);
	} catch (err) {
		errEl.textContent = err.message;
		errEl.classList.remove('hidden');
	}
});

document.getElementById('logout-btn').addEventListener('click', async () => {
	try {
		await api('/api/auth/logout', { method: 'POST' });
	} catch (_) {}
	window.location.href = '/';
});

/* Navigation & Browser History Routing */
document.getElementById('sidebar-nav').addEventListener('click', (e) => {
	const btn = e.target.closest('.nav-item');
	if (!btn || !btn.dataset.page) return;
	navigateTo(btn.dataset.page);
});

const PAGE_META = {
	dashboard: ['Executive Dashboard', 'Real-time clothing inventory, wholesale & retail sales overview'],
	products: ['Products & Size/Color Variants', 'Manage apparel styles, SKUs, retail & wholesale pricing'],
	inventory: ['Inventory & Stock Ledger', 'Live warehouse quantities, low-stock alerts & audit trail'],
	procurement: ['Suppliers & Purchase Orders', 'Manage textile vendors and replenish garment inventory'],
	sales: ['Sales, POS & Customers', 'Create retail/wholesale invoices and track receivables'],
	payments: ['Payment Gateways & Merchant Accounts', 'Manage MFS, Bank & Merchant accounts shown on Client Checkout'],
	users: ['Users & Role Management', 'Manage ERP staff accounts and role permissions (Admin)']
};

function getPageFromHash() {
	const hashPage = window.location.hash.replace(/^#/, '');
	if (!PAGE_META[hashPage]) return 'dashboard';
	if (hashPage === 'users' && !isAdmin()) return 'dashboard';
	return hashPage;
}

window.addEventListener('popstate', (event) => {
	if (!state.user) return;
	closeModal();
	const nextPage = (event.state && event.state.page && PAGE_META[event.state.page])
		? (event.state.page === 'users' && !isAdmin() ? 'dashboard' : event.state.page)
		: getPageFromHash();
	if (!window.location.hash) {
		window.history.replaceState({ page: nextPage }, '', `#${nextPage}`);
	}
	navigateTo(nextPage, { updateHistory: false });
});

async function navigateTo(page, { updateHistory = true } = {}) {
	if (!PAGE_META[page]) page = 'dashboard';
	if (page === 'users' && !isAdmin()) page = 'dashboard';

	if (updateHistory && window.location.hash !== `#${page}`) {
		window.history.pushState({ page }, '', `#${page}`);
	}

	state.page = page;
	document.querySelectorAll('.nav-item').forEach(btn => {
		btn.classList.toggle('active', btn.dataset.page === page);
	});
	const [title, subtitle] = PAGE_META[page] || ['ERP', ''];
	document.getElementById('page-title').textContent = title;
	document.getElementById('page-subtitle').textContent = subtitle;
	document.getElementById('topbar-actions').innerHTML = '';
	document.getElementById('page-content').innerHTML = '<div class="card"><div class="card-body">Loading...</div></div>';

	try {
		if (page === 'dashboard') await renderDashboard();
		else if (page === 'products') await renderProducts();
		else if (page === 'inventory') await renderInventory();
		else if (page === 'procurement') await renderProcurement();
		else if (page === 'sales') await renderSales();
		else if (page === 'payments') await renderPayments();
		else if (page === 'users') await renderUsers();
	} catch (err) {
		document.getElementById('page-content').innerHTML =
			`<div class="alert alert-danger">${esc(err.message)}</div>`;
	}
}

/* ==================== 1. DASHBOARD ==================== */
async function renderDashboard() {
	const summary = await api('/api/dashboard/summary');
	const actions = document.getElementById('topbar-actions');
	actions.innerHTML = `<button class="btn btn-primary" onclick="navigateTo('sales')">+ New Sale / Invoice</button>`;

	const totalRev = Number(summary.totalRevenue || 0);
	const retailPct = totalRev > 0 ? Math.round((Number(summary.retailRevenue) / totalRev) * 100) : 50;
	const wholesalePct = 100 - retailPct;

	document.getElementById('page-content').innerHTML = `
		<div class="kpi-grid">
			<div class="kpi-card">
				<div class="kpi-label">Total Sales Revenue</div>
				<div class="kpi-value">${money(summary.totalRevenue)}</div>
				<div class="kpi-sub">${summary.totalSalesOrders} active invoices</div>
			</div>
			<div class="kpi-card">
				<div class="kpi-label">Inventory Valuation (Cost)</div>
				<div class="kpi-value">${money(summary.inventoryCostValue)}</div>
				<div class="kpi-sub">Retail value: ${money(summary.inventoryRetailValue)}</div>
			</div>
			<div class="kpi-card">
				<div class="kpi-label">Active Catalog &amp; Units</div>
				<div class="kpi-value">${summary.totalUnitsInStock} pcs</div>
				<div class="kpi-sub">${summary.totalProducts} styles · ${summary.totalVariants} size/color SKUs</div>
			</div>
			<div class="kpi-card">
				<div class="kpi-label">Low Stock Alerts</div>
				<div class="kpi-value" style="color:${summary.lowStockCount > 0 ? 'var(--danger)' : 'var(--success)'}">${summary.lowStockCount}</div>
				<div class="kpi-sub">${summary.pendingPurchaseOrders} open purchase order(s)</div>
			</div>
			<div class="kpi-card">
				<div class="kpi-label">Unpaid Receivables</div>
				<div class="kpi-value" style="color:${Number(summary.unpaidReceivables) > 0 ? 'var(--warning)' : 'var(--success)'}">${money(summary.unpaidReceivables)}</div>
				<div class="kpi-sub">Unpaid invoices</div>
			</div>
		</div>

		<div class="card">
			<div class="card-header">
				<h3>Revenue Mix: Retail vs Wholesale</h3>
				<span class="badge badge-purple">Live Channel Split</span>
			</div>
			<div class="card-body">
				<div class="channel-bar">
					<div class="channel-retail" style="width:${retailPct}%"></div>
					<div class="channel-wholesale" style="width:${wholesalePct}%"></div>
				</div>
				<div class="channel-legend">
					<div><span class="dot" style="background:#4f46e5"></span><strong>Retail:</strong> ${money(summary.retailRevenue)} (${retailPct}%)</div>
					<div><span class="dot" style="background:#10b981"></span><strong>Wholesale:</strong> ${money(summary.wholesaleRevenue)} (${wholesalePct}%)</div>
				</div>
			</div>
		</div>

		<div class="grid-2">
			<div class="card">
				<div class="card-header">
					<h3>Low Stock Watchlist</h3>
					<button class="btn btn-outline btn-sm" onclick="navigateTo('procurement')">Restock via PO</button>
				</div>
				<div class="table-wrap">
					<table>
						<thead><tr><th>SKU</th><th>Garment</th><th>Size / Color</th><th class="num">Stock</th><th class="num">Reorder</th></tr></thead>
						<tbody>
							${summary.lowStockItems.length ? summary.lowStockItems.map(v => `
								<tr>
									<td><strong>${esc(v.sku)}</strong></td>
									<td>${esc(v.productName)}</td>
									<td>${esc(v.size)} / ${esc(v.color)}</td>
									<td class="num"><span class="badge badge-danger">${v.stockQuantity}</span></td>
									<td class="num">${v.reorderLevel}</td>
								</tr>
							`).join('') : '<tr><td colspan="5" style="text-align:center;color:var(--text-muted)">All SKUs are above reorder level.</td></tr>'}
						</tbody>
					</table>
				</div>
			</div>

			<div class="card">
				<div class="card-header">
					<h3>Recent Invoices</h3>
					<button class="btn btn-outline btn-sm" onclick="navigateTo('sales')">View All</button>
				</div>
				<div class="table-wrap">
					<table>
						<thead><tr><th>Invoice</th><th>Customer</th><th>Channel</th><th>Payment</th><th class="num">Total</th></tr></thead>
						<tbody>
							${summary.recentOrders.map(o => `
								<tr>
									<td><strong>${esc(o.invoiceNumber)}</strong></td>
									<td>${esc(o.customerName)}</td>
									<td><span class="badge ${o.channel === 'WHOLESALE' ? 'badge-purple' : 'badge-info'}">${o.channel}</span></td>
									<td>${paymentBadge(o.paymentStatus)}</td>
									<td class="num"><strong>${money(o.totalAmount)}</strong></td>
								</tr>
							`).join('')}
						</tbody>
					</table>
				</div>
			</div>
		</div>
	`;
}

/* ==================== 2. PRODUCTS & VARIANTS ==================== */
function calcAutoPrice(cost, markupPercent) {
	const c = Number(cost);
	if (!Number.isFinite(c) || c < 0) return '';
	return (c * (1 + Number(markupPercent || 0) / 100)).toFixed(2);
}

function bindAutoPricePreview(costInputId, wholesaleInputId, retailInputId) {
	const costEl = document.getElementById(costInputId);
	const wsEl = document.getElementById(wholesaleInputId);
	const rtEl = document.getElementById(retailInputId);
	const sync = () => {
		if (costEl.value === '') {
			wsEl.value = '';
			rtEl.value = '';
			return;
		}
		wsEl.value = calcAutoPrice(costEl.value, state.pricingRule.wholesaleMarkupPercent);
		rtEl.value = calcAutoPrice(costEl.value, state.pricingRule.retailMarkupPercent);
	};
	costEl.addEventListener('input', sync);
	sync();
}

function openPricingRulesModal() {
	const r = state.pricingRule;
	openModal('Auto-Pricing Markup Rules', `
		<form id="pricing-rule-form" class="form-stack">
			<p style="font-size:13px;color:var(--text-muted)">
				When adding or editing a garment variant, you only enter the <strong>Cost Price</strong>.
				Wholesale and Retail prices are calculated automatically using these markup percentages.
			</p>
			<div class="form-grid">
				<div class="field">
					<label>Wholesale Markup (%) *</label>
					<input name="wholesaleMarkupPercent" id="rule-ws-pct" type="number" step="0.01" min="0" value="${r.wholesaleMarkupPercent}" required />
				</div>
				<div class="field">
					<label>Retail Markup (%) *</label>
					<input name="retailMarkupPercent" id="rule-rt-pct" type="number" step="0.01" min="0" value="${r.retailMarkupPercent}" required />
				</div>
			</div>
			<div id="rule-example" class="field-hint" style="background:#f8fafc;padding:10px 12px;border-radius:8px;border:1px solid var(--border)"></div>
			<div class="modal-footer">
				<button type="button" class="btn btn-outline" onclick="closeModal()">Cancel</button>
				<button type="submit" class="btn btn-primary">Save Pricing Rules</button>
			</div>
		</form>
	`);
	const wsPctEl = document.getElementById('rule-ws-pct');
	const rtPctEl = document.getElementById('rule-rt-pct');
	const exampleEl = document.getElementById('rule-example');
	const updateExample = () => {
		const sampleCost = 1000;
		const ws = calcAutoPrice(sampleCost, wsPctEl.value);
		const rt = calcAutoPrice(sampleCost, rtPctEl.value);
		exampleEl.innerHTML = `Example for <strong>Cost ৳1,000</strong> &rarr; Wholesale: <strong>${money(ws)}</strong> (+${wsPctEl.value || 0}%) · Retail: <strong>${money(rt)}</strong> (+${rtPctEl.value || 0}%)`;
	};
	wsPctEl.addEventListener('input', updateExample);
	rtPctEl.addEventListener('input', updateExample);
	updateExample();

	document.getElementById('pricing-rule-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		const fd = Object.fromEntries(new FormData(e.target));
		try {
			state.pricingRule = await api('/api/pricing-rules', {
				method: 'PUT',
				body: JSON.stringify({
					wholesaleMarkupPercent: Number(fd.wholesaleMarkupPercent),
					retailMarkupPercent: Number(fd.retailMarkupPercent)
				})
			});
			toast('Auto-pricing markup rules saved!');
			closeModal();
			await renderProducts();
		} catch (err) { toast(err.message, 'error'); }
	});
}

async function renderProducts() {
	const [categories, products, pricingRule] = await Promise.all([
		api('/api/categories'),
		api('/api/products'),
		api('/api/pricing-rules')
	]);
	state.categories = categories;
	state.products = products;
	if (pricingRule) state.pricingRule = pricingRule;

	if (canManage()) {
		const wsPct = Number(state.pricingRule.wholesaleMarkupPercent);
		const rtPct = Number(state.pricingRule.retailMarkupPercent);
		document.getElementById('topbar-actions').innerHTML = `
			<button class="btn btn-outline" id="btn-pricing-rules">⚙️ Pricing (+${wsPct}% / +${rtPct}%)</button>
			<button class="btn btn-outline" id="btn-new-category">+ Category</button>
			<button class="btn btn-primary" id="btn-new-product">+ New Clothing Style</button>
		`;
		document.getElementById('btn-pricing-rules').addEventListener('click', openPricingRulesModal);
		document.getElementById('btn-new-category').addEventListener('click', openCategoryModal);
		document.getElementById('btn-new-product').addEventListener('click', openProductModal);
	}

	drawProductsView();
}

function drawProductsView() {
	const search = state.productSearch.toLowerCase();
	const catId = state.productCategoryFilter;
	const filtered = state.products.filter(p => {
		const matchCat = !catId || String(p.categoryId) === String(catId);
		const matchText = !search ||
			p.name.toLowerCase().includes(search) ||
			p.styleCode.toLowerCase().includes(search) ||
			(p.brand || '').toLowerCase().includes(search) ||
			p.variants.some(v => v.sku.toLowerCase().includes(search) || v.color.toLowerCase().includes(search));
		return matchCat && matchText;
	});

	document.getElementById('page-content').innerHTML = `
		<div class="card">
			<div class="card-header">
				<div class="toolbar">
					<input id="prod-search" type="search" placeholder="Search style, SKU, brand, color..." value="${esc(state.productSearch)}" style="min-width:260px" />
					<select id="prod-cat-filter">
						<option value="">All Categories</option>
						${state.categories.map(c => `<option value="${c.id}" ${String(catId) === String(c.id) ? 'selected' : ''}>${esc(c.name)}</option>`).join('')}
					</select>
				</div>
				<span class="badge badge-neutral">${filtered.length} style(s)</span>
			</div>
		</div>

		${filtered.map(p => `
			<div class="card">
				<div class="card-header">
					<div class="prod-header-left">
						${p.imageUrl
							? `<img src="${esc(p.imageUrl)}" alt="${esc(p.name)}" class="prod-thumb" />`
							: `<div class="prod-thumb placeholder">👕</div>`}
						<div>
							<h3>${esc(p.name)} <span class="badge badge-purple" style="margin-left:8px">${esc(p.styleCode)}</span>${!p.active ? ' <span class="badge badge-danger" style="margin-left:6px">Hidden on Shop</span>' : ''}</h3>
							<div style="font-size:12px;color:var(--text-muted);margin-top:3px">
								${esc(p.categoryName)} · Brand: ${esc(p.brand || 'N/A')} · Fabric: ${esc(p.fabric || 'N/A')} · Season: ${esc(p.season || 'All-Season')}
							</div>
						</div>
					</div>
					<div class="toolbar">
						<span class="badge badge-info">Total Stock: ${p.totalStock} pcs</span>
						${canManage() ? `<button class="btn btn-outline btn-sm" onclick="openEditProductModal(${p.id})">✏️ Edit Details</button>` : ''}
						${canManage() ? `<button class="btn btn-outline btn-sm" onclick="openImageModal(${p.id}, '${esc(p.name)}', '${esc(p.imageUrl || '')}')">📷 ${p.imageUrl ? 'Change Photo' : 'Add Photo'}</button>` : ''}
						${canManage() ? `<button class="btn btn-outline btn-sm" onclick="openVariantModal(${p.id}, '${esc(p.styleCode)}')">+ Add Size/Color</button>` : ''}
					</div>
				</div>
				<div class="table-wrap">
					<table>
						<thead>
							<tr>
								<th>SKU</th><th>Size</th><th>Color</th>
								<th class="num">Cost</th><th class="num">Wholesale</th><th class="num">Retail</th>
								<th class="num">Stock</th><th>Status</th>${canManage() ? '<th>Action</th>' : ''}
							</tr>
						</thead>
						<tbody>
							${p.variants.length ? p.variants.map(v => `
								<tr>
									<td><strong>${esc(v.sku)}</strong></td>
									<td><span class="badge badge-neutral">${esc(v.size)}</span></td>
									<td>${esc(v.color)}</td>
									<td class="num">${money(v.costPrice)}</td>
									<td class="num">${money(v.wholesalePrice)}</td>
									<td class="num"><strong>${money(v.retailPrice)}</strong></td>
									<td class="num"><strong>${v.stockQuantity}</strong></td>
									<td>${v.lowStock ? '<span class="badge badge-danger">Low Stock</span>' : '<span class="badge badge-success">In Stock</span>'}</td>
									${canManage() ? `<td><button class="btn btn-outline btn-sm" onclick="openEditVariantModal(${p.id}, ${v.id})">Edit</button></td>` : ''}
								</tr>
							`).join('') : `<tr><td colspan="${canManage() ? 9 : 8}" style="color:var(--text-muted)">No variants added yet.</td></tr>`}
						</tbody>
					</table>
				</div>
			</div>
		`).join('')}
	`;

	document.getElementById('prod-search').addEventListener('input', (e) => {
		state.productSearch = e.target.value;
		drawProductsView();
	});
	document.getElementById('prod-cat-filter').addEventListener('change', (e) => {
		state.productCategoryFilter = e.target.value;
		drawProductsView();
	});
}

function openCategoryModal() {
	openModal('New Clothing Category', `
		<form id="cat-form" class="form-stack">
			<div class="form-grid">
				<div class="field"><label>Code *</label><input name="code" placeholder="e.g. KIDS" required /></div>
				<div class="field"><label>Name *</label><input name="name" placeholder="e.g. Kids Apparel" required /></div>
				<div class="field full"><label>Description</label><input name="description" placeholder="Short description" /></div>
			</div>
			<div class="modal-footer">
				<button type="button" class="btn btn-outline" onclick="closeModal()">Cancel</button>
				<button type="submit" class="btn btn-primary">Create Category</button>
			</div>
		</form>
	`);
	document.getElementById('cat-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		const fd = new FormData(e.target);
		try {
			await api('/api/categories', { method: 'POST', body: JSON.stringify(Object.fromEntries(fd)) });
			toast('Category created');
			closeModal();
			await renderProducts();
		} catch (err) { toast(err.message, 'error'); }
	});
}

async function openProductModal() {
	let nextCode = 'AUTO';
	try {
		const res = await api('/api/products/next-style-code');
		nextCode = res.styleCode || 'AUTO';
	} catch (_) {}

	openModal('New Clothing Style + Initial Variant', `
		<form id="prod-form" class="form-stack">
			<div class="form-grid">
				<div class="field">
					<label>Style Code (Auto-Generated by Serial)</label>
					<input name="styleCode" id="prod-style-code" value="${esc(nextCode)}" readonly class="readonly-input" />
				</div>
				<div class="field"><label>Product / Dress Name *</label><input name="name" placeholder="Floral Georgette Maxi Dress" required /></div>
				<div class="field">
					<label>Category *</label>
					<select name="categoryId" required>
						${state.categories.map(c => `<option value="${c.id}">${esc(c.name)}</option>`).join('')}
					</select>
				</div>
				<div class="field"><label>Brand</label><input name="brand" placeholder="Urban Loom" /></div>
				<div class="field"><label>Fabric</label><input name="fabric" placeholder="100% Cotton / Georgette" /></div>
				<div class="field"><label>Season</label><input name="season" placeholder="All-Season / Spring-Summer" /></div>
				<div class="field full"><label>Short Description (shown to clients)</label><input name="description" placeholder="Soft breathable dress with tailored finish" /></div>
				<div class="field full">
					<label>Dress Image (Import from Computer — shown on Client Storefront)</label>
					<div class="image-upload-box">
						<img id="prod-img-preview" class="img-preview hidden" alt="Dress preview" />
						<div class="image-upload-controls">
							<input type="file" id="prod-img-file" accept="image/png,image/jpeg,image/webp,image/gif" />
							<span class="field-hint">JPG, PNG, WEBP or GIF (max 5 MB)</span>
						</div>
					</div>
				</div>
			</div>
			<hr style="border:none;border-top:1px solid var(--border)" />
			<strong style="font-size:13px">First Size/Color Variant</strong>
			<div class="form-grid">
				<div class="field"><label>SKU *</label><input name="sku" id="prod-sku" placeholder="${esc(nextCode)}-BLK-L" required /></div>
				<div class="field"><label>Size *</label><input name="size" id="prod-size" placeholder="L" required /></div>
				<div class="field"><label>Color *</label><input name="color" id="prod-color" placeholder="Black" required /></div>
				<div class="field"><label>Cost Price (BDT) *</label><input name="costPrice" id="prod-cost" type="number" step="0.01" min="0" placeholder="e.g. 1000" required /></div>
				<div class="field"><label>Wholesale Price (Auto +${Number(state.pricingRule.wholesaleMarkupPercent)}%)</label><input id="prod-wholesale-preview" readonly class="readonly-input" placeholder="Auto calculated" /></div>
				<div class="field"><label>Retail Price (Auto +${Number(state.pricingRule.retailMarkupPercent)}%)</label><input id="prod-retail-preview" readonly class="readonly-input" placeholder="Auto calculated" /></div>
				<div class="field"><label>Opening Stock *</label><input name="stockQuantity" type="number" value="20" min="0" required /></div>
				<div class="field"><label>Reorder Level *</label><input name="reorderLevel" type="number" value="10" min="0" required /></div>
			</div>
			<div class="modal-footer">
				<button type="button" class="btn btn-outline" onclick="closeModal()">Cancel</button>
				<button type="submit" class="btn btn-primary" id="btn-save-product">Save Clothing Style</button>
			</div>
		</form>
	`);

	bindAutoPricePreview('prod-cost', 'prod-wholesale-preview', 'prod-retail-preview');

	const skuInput = document.getElementById('prod-sku');
	const sizeInput = document.getElementById('prod-size');
	const colorInput = document.getElementById('prod-color');
	let skuTouched = false;
	skuInput.addEventListener('input', () => { skuTouched = true; });
	function autoSuggestSku() {
		if (skuTouched || !nextCode || nextCode === 'AUTO') return;
		const clr = (colorInput.value || '').trim().replace(/[^a-zA-Z0-9]/g, '').substring(0, 3).toUpperCase();
		const sz = (sizeInput.value || '').trim().replace(/[^a-zA-Z0-9]/g, '').toUpperCase();
		if (clr || sz) {
			skuInput.value = [nextCode, clr, sz].filter(Boolean).join('-');
		}
	}
	sizeInput.addEventListener('input', autoSuggestSku);
	colorInput.addEventListener('input', autoSuggestSku);

	const fileInput = document.getElementById('prod-img-file');
	const previewImg = document.getElementById('prod-img-preview');
	fileInput.addEventListener('change', () => {
		const f = fileInput.files && fileInput.files[0];
		if (f) {
			previewImg.src = URL.createObjectURL(f);
			previewImg.classList.remove('hidden');
		} else {
			previewImg.src = '';
			previewImg.classList.add('hidden');
		}
	});

	document.getElementById('prod-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		const saveBtn = document.getElementById('btn-save-product');
		saveBtn.disabled = true;
		saveBtn.textContent = 'Saving...';
		const fd = Object.fromEntries(new FormData(e.target));
		try {
			let imageUrl = null;
			const file = fileInput.files && fileInput.files[0];
			if (file) {
				const uploadRes = await uploadMultipart('/api/products/upload-image', file);
				imageUrl = uploadRes.imageUrl;
			}
			const created = await api('/api/products', {
				method: 'POST',
				body: JSON.stringify({
					styleCode: '',
					name: fd.name,
					categoryId: Number(fd.categoryId),
					brand: fd.brand,
					fabric: fd.fabric,
					season: fd.season,
					description: fd.description,
					imageUrl,
					variants: [{
						sku: fd.sku,
						size: fd.size,
						color: fd.color,
						costPrice: Number(fd.costPrice),
						wholesalePrice: null,
						retailPrice: null,
						stockQuantity: Number(fd.stockQuantity),
						reorderLevel: Number(fd.reorderLevel)
					}]
				})
			});
			toast(`Created ${created.name} (${created.styleCode})`);
			closeModal();
			await renderProducts();
		} catch (err) {
			toast(err.message, 'error');
			saveBtn.disabled = false;
			saveBtn.textContent = 'Save Clothing Style';
		}
	});
}

window.openEditProductModal = function(productId) {
	const p = state.products.find(x => x.id === productId);
	if (!p) return;
	openModal(`Edit Dress Details — ${p.styleCode}`, `
		<form id="edit-prod-form" class="form-stack">
			<div class="form-grid">
				<div class="field">
					<label>Style Code</label>
					<input value="${esc(p.styleCode)}" readonly class="readonly-input" />
				</div>
				<div class="field"><label>Product / Dress Name *</label><input name="name" value="${esc(p.name)}" required /></div>
				<div class="field">
					<label>Category *</label>
					<select name="categoryId" required>
						${state.categories.map(c => `<option value="${c.id}" ${c.id === p.categoryId ? 'selected' : ''}>${esc(c.name)}</option>`).join('')}
					</select>
				</div>
				<div class="field"><label>Brand</label><input name="brand" value="${esc(p.brand || '')}" /></div>
				<div class="field"><label>Fabric</label><input name="fabric" value="${esc(p.fabric || '')}" /></div>
				<div class="field"><label>Season</label><input name="season" value="${esc(p.season || '')}" /></div>
				<div class="field full"><label>Description (shown to clients)</label><input name="description" value="${esc(p.description || '')}" /></div>
				<div class="field">
					<label>Storefront Visibility</label>
					<select name="active">
						<option value="true" ${p.active ? 'selected' : ''}>Active (Visible on Client Shop)</option>
						<option value="false" ${!p.active ? 'selected' : ''}>Hidden (Not shown on Client Shop)</option>
					</select>
				</div>
				<div class="field full">
					<label>Update Dress Photo (Optional)</label>
					<div class="image-upload-box">
						<img id="edit-prod-img-preview" class="img-preview ${p.imageUrl ? '' : 'hidden'}" src="${esc(p.imageUrl || '')}" alt="Dress preview" />
						<div class="image-upload-controls">
							<input type="file" id="edit-prod-img-file" accept="image/png,image/jpeg,image/webp,image/gif" />
							<span class="field-hint">Leave empty to keep existing photo, or pick a new image (max 5 MB).</span>
						</div>
					</div>
				</div>
			</div>
			<div class="modal-footer">
				<button type="button" class="btn btn-outline" onclick="closeModal()">Cancel</button>
				<button type="submit" class="btn btn-primary" id="btn-update-prod">Save Changes</button>
			</div>
		</form>
	`);

	const imgInput = document.getElementById('edit-prod-img-file');
	const imgPreview = document.getElementById('edit-prod-img-preview');
	imgInput.addEventListener('change', () => {
		const f = imgInput.files && imgInput.files[0];
		if (f) {
			imgPreview.src = URL.createObjectURL(f);
			imgPreview.classList.remove('hidden');
		}
	});

	document.getElementById('edit-prod-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		const btn = document.getElementById('btn-update-prod');
		btn.disabled = true;
		btn.textContent = 'Saving...';
		const fd = Object.fromEntries(new FormData(e.target));
		try {
			await api(`/api/products/${productId}`, {
				method: 'PUT',
				body: JSON.stringify({
					name: fd.name,
					categoryId: Number(fd.categoryId),
					brand: fd.brand,
					fabric: fd.fabric,
					season: fd.season,
					description: fd.description,
					active: fd.active === 'true'
				})
			});
			const f = imgInput.files && imgInput.files[0];
			if (f) {
				await uploadMultipart(`/api/products/${productId}/image`, f);
			}
			toast('Dress details updated!');
			closeModal();
			await renderProducts();
		} catch (err) {
			toast(err.message, 'error');
			btn.disabled = false;
			btn.textContent = 'Save Changes';
		}
	});
};

window.openEditVariantModal = function(productId, variantId) {
	const p = state.products.find(x => x.id === productId);
	const v = p?.variants.find(x => x.id === variantId);
	if (!p || !v) return;
	openModal(`Edit Variant — ${v.sku}`, `
		<form id="edit-var-form" class="form-stack">
			<div class="form-grid">
				<div class="field"><label>SKU</label><input value="${esc(v.sku)}" readonly class="readonly-input" /></div>
				<div class="field"><label>Size *</label><input name="size" value="${esc(v.size)}" required /></div>
				<div class="field"><label>Color *</label><input name="color" value="${esc(v.color)}" required /></div>
				<div class="field"><label>Barcode</label><input name="barcode" value="${esc(v.barcode || '')}" /></div>
				<div class="field"><label>Cost Price (BDT) *</label><input name="costPrice" id="edit-var-cost" type="number" step="0.01" min="0" value="${v.costPrice}" required /></div>
				<div class="field"><label>Wholesale Price (Auto +${Number(state.pricingRule.wholesaleMarkupPercent)}%)</label><input id="edit-var-ws-preview" readonly class="readonly-input" /></div>
				<div class="field"><label>Retail Price (Auto +${Number(state.pricingRule.retailMarkupPercent)}%)</label><input id="edit-var-rt-preview" readonly class="readonly-input" /></div>
				<div class="field"><label>Reorder Level *</label><input name="reorderLevel" type="number" min="0" value="${v.reorderLevel}" required /></div>
			</div>
			<div class="field-hint">Current stock is <strong>${v.stockQuantity} pcs</strong>. Wholesale &amp; Retail prices auto-update from Cost Price using your pricing rules.</div>
			<div class="modal-footer">
				<button type="button" class="btn btn-outline" onclick="closeModal()">Cancel</button>
				<button type="submit" class="btn btn-primary">Save Variant Changes</button>
			</div>
		</form>
	`);
	bindAutoPricePreview('edit-var-cost', 'edit-var-ws-preview', 'edit-var-rt-preview');
	document.getElementById('edit-var-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		const fd = Object.fromEntries(new FormData(e.target));
		try {
			await api(`/api/products/variants/${variantId}`, {
				method: 'PUT',
				body: JSON.stringify({
					size: fd.size,
					color: fd.color,
					barcode: fd.barcode,
					costPrice: Number(fd.costPrice),
					wholesalePrice: null,
					retailPrice: null,
					reorderLevel: Number(fd.reorderLevel)
				})
			});
			toast(`Variant ${v.sku} updated!`);
			closeModal();
			await renderProducts();
		} catch (err) { toast(err.message, 'error'); }
	});
};

window.openImageModal = function(productId, productName, currentImageUrl) {
	openModal(`Dress Photo — ${productName}`, `
		<form id="img-upload-form" class="form-stack">
			<div class="image-upload-box">
				<img id="edit-img-preview" class="img-preview ${currentImageUrl ? '' : 'hidden'}" src="${esc(currentImageUrl)}" alt="Dress preview" />
				<div class="image-upload-controls">
					<input type="file" id="edit-img-file" accept="image/png,image/jpeg,image/webp,image/gif" required />
					<span class="field-hint">Select a dress photo (JPG, PNG, WEBP, GIF — max 5 MB). It will immediately appear in the Client Storefront.</span>
				</div>
			</div>
			<div class="modal-footer">
				<button type="button" class="btn btn-outline" onclick="closeModal()">Cancel</button>
				<button type="submit" class="btn btn-primary" id="btn-upload-photo">Upload &amp; Save Photo</button>
			</div>
		</form>
	`);
	const input = document.getElementById('edit-img-file');
	const preview = document.getElementById('edit-img-preview');
	input.addEventListener('change', () => {
		const f = input.files && input.files[0];
		if (f) {
			preview.src = URL.createObjectURL(f);
			preview.classList.remove('hidden');
		}
	});
	document.getElementById('img-upload-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		const f = input.files && input.files[0];
		if (!f) return;
		const btn = document.getElementById('btn-upload-photo');
		btn.disabled = true;
		btn.textContent = 'Uploading...';
		try {
			await uploadMultipart(`/api/products/${productId}/image`, f);
			toast('Dress photo updated — now visible on Client Storefront!');
			closeModal();
			await renderProducts();
		} catch (err) {
			toast(err.message, 'error');
			btn.disabled = false;
			btn.textContent = 'Upload & Save Photo';
		}
	});
};

window.openVariantModal = function(productId, styleCode) {
	openModal(`Add Variant to ${styleCode}`, `
		<form id="var-form" class="form-stack">
			<div class="form-grid">
				<div class="field"><label>SKU *</label><input name="sku" placeholder="${esc(styleCode)}-RED-M" required /></div>
				<div class="field"><label>Size *</label><input name="size" placeholder="M" required /></div>
				<div class="field"><label>Color *</label><input name="color" placeholder="Crimson Red" required /></div>
				<div class="field"><label>Barcode</label><input name="barcode" placeholder="Optional barcode" /></div>
				<div class="field"><label>Cost Price (BDT) *</label><input name="costPrice" id="var-cost" type="number" step="0.01" min="0" placeholder="e.g. 1000" required /></div>
				<div class="field"><label>Wholesale Price (Auto +${Number(state.pricingRule.wholesaleMarkupPercent)}%)</label><input id="var-ws-preview" readonly class="readonly-input" placeholder="Auto calculated" /></div>
				<div class="field"><label>Retail Price (Auto +${Number(state.pricingRule.retailMarkupPercent)}%)</label><input id="var-rt-preview" readonly class="readonly-input" placeholder="Auto calculated" /></div>
				<div class="field"><label>Opening Stock *</label><input name="stockQuantity" type="number" value="15" min="0" required /></div>
				<div class="field"><label>Reorder Level *</label><input name="reorderLevel" type="number" value="10" min="0" required /></div>
			</div>
			<div class="modal-footer">
				<button type="button" class="btn btn-outline" onclick="closeModal()">Cancel</button>
				<button type="submit" class="btn btn-primary">Add Variant</button>
			</div>
		</form>
	`);
	bindAutoPricePreview('var-cost', 'var-ws-preview', 'var-rt-preview');
	document.getElementById('var-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		const fd = Object.fromEntries(new FormData(e.target));
		try {
			await api(`/api/products/${productId}/variants`, {
				method: 'POST',
				body: JSON.stringify({
					sku: fd.sku,
					size: fd.size,
					color: fd.color,
					barcode: fd.barcode,
					costPrice: Number(fd.costPrice),
					wholesalePrice: null,
					retailPrice: null,
					stockQuantity: Number(fd.stockQuantity),
					reorderLevel: Number(fd.reorderLevel)
				})
			});
			toast('Variant added');
			closeModal();
			await renderProducts();
		} catch (err) { toast(err.message, 'error'); }
	});
};

/* ==================== 3. INVENTORY & STOCK LEDGER ==================== */
async function renderInventory() {
	const [inventory, movements] = await Promise.all([
		api(`/api/inventory?lowStockOnly=${state.lowStockOnly}`),
		api('/api/inventory/movements')
	]);
	state.inventory = inventory;
	state.movements = movements;

	document.getElementById('topbar-actions').innerHTML = `
		<button class="btn ${state.lowStockOnly ? 'btn-danger' : 'btn-outline'}" id="btn-toggle-low">
			${state.lowStockOnly ? 'Showing Low Stock Only' : 'Filter: Low Stock Only'}
		</button>
		${canManage() ? '<button class="btn btn-primary" id="btn-adjust-stock">± Adjust Stock</button>' : ''}
	`;
	document.getElementById('btn-toggle-low').addEventListener('click', () => {
		state.lowStockOnly = !state.lowStockOnly;
		renderInventory();
	});
	if (canManage()) {
		document.getElementById('btn-adjust-stock').addEventListener('click', openAdjustStockModal);
	}

	document.getElementById('page-content').innerHTML = `
		<div class="card">
			<div class="card-header">
				<h3>Current Stock by SKU (${inventory.length})</h3>
			</div>
			<div class="table-wrap">
				<table>
					<thead>
						<tr>
							<th>SKU</th><th>Product</th><th>Size / Color</th><th>Category</th>
							<th class="num">Cost</th><th class="num">Stock</th><th class="num">Reorder</th><th>Status</th>
						</tr>
					</thead>
					<tbody>
						${inventory.map(v => `
							<tr>
								<td><strong>${esc(v.sku)}</strong></td>
								<td>${esc(v.productName)}</td>
								<td>${esc(v.size)} / ${esc(v.color)}</td>
								<td>${esc(v.categoryName)}</td>
								<td class="num">${money(v.costPrice)}</td>
								<td class="num"><strong>${v.stockQuantity}</strong></td>
								<td class="num">${v.reorderLevel}</td>
								<td>${v.lowStock ? '<span class="badge badge-danger">Low Stock</span>' : '<span class="badge badge-success">Healthy</span>'}</td>
							</tr>
						`).join('')}
					</tbody>
				</table>
			</div>
		</div>

		<div class="card">
			<div class="card-header">
				<h3>Stock Movement Audit Ledger</h3>
				<span class="badge badge-neutral">${movements.length} entry(s)</span>
			</div>
			<div class="table-wrap">
				<table>
					<thead>
						<tr><th>Type</th><th>SKU</th><th>Product</th><th class="num">Change</th><th class="num">Balance</th><th>Reference</th><th>Note</th><th>By</th></tr>
					</thead>
					<tbody>
						${movements.slice(0, 40).map(m => `
							<tr>
								<td>${movementBadge(m.movementType)}</td>
								<td><strong>${esc(m.sku)}</strong></td>
								<td>${esc(m.productName)} (${esc(m.size)}/${esc(m.color)})</td>
								<td class="num" style="font-weight:700;color:${m.quantityChange >= 0 ? 'var(--success)' : 'var(--danger)'}">
									${m.quantityChange >= 0 ? '+' : ''}${m.quantityChange}
								</td>
								<td class="num">${m.balanceAfter}</td>
								<td>${esc(m.referenceCode)}</td>
								<td>${esc(m.note)}</td>
								<td>${esc(m.performedBy)}</td>
							</tr>
						`).join('')}
					</tbody>
				</table>
			</div>
		</div>
	`;
}

async function openAdjustStockModal() {
	const allVars = await api('/api/inventory?lowStockOnly=false');
	openModal('Manual Stock Adjustment', `
		<form id="adj-form" class="form-stack">
			<div class="field">
				<label>Select Garment SKU *</label>
				<select name="variantId" required>
					${allVars.map(v => `<option value="${v.id}">${esc(v.sku)} — ${esc(v.productName)} (${esc(v.size)}/${esc(v.color)}) [Stock: ${v.stockQuantity}]</option>`).join('')}
				</select>
			</div>
			<div class="field">
				<label>Quantity Change (+ to add, - to deduct) *</label>
				<input name="quantityChange" type="number" placeholder="e.g. 10 or -3" required />
			</div>
			<div class="field">
				<label>Audit Reason / Note *</label>
				<input name="note" placeholder="e.g. Physical warehouse cycle count correction" required />
			</div>
			<div class="modal-footer">
				<button type="button" class="btn btn-outline" onclick="closeModal()">Cancel</button>
				<button type="submit" class="btn btn-primary">Apply Adjustment</button>
			</div>
		</form>
	`);
	document.getElementById('adj-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		const fd = Object.fromEntries(new FormData(e.target));
		try {
			await api('/api/inventory/adjust', {
				method: 'POST',
				body: JSON.stringify({
					variantId: Number(fd.variantId),
					quantityChange: Number(fd.quantityChange),
					note: fd.note
				})
			});
			toast('Stock adjusted & logged');
			closeModal();
			await renderInventory();
		} catch (err) { toast(err.message, 'error'); }
	});
}

/* ==================== 4. PROCUREMENT (SUPPLIERS & PO) ==================== */
async function renderProcurement() {
	const [suppliers, pos, variants] = await Promise.all([
		api('/api/suppliers'),
		api('/api/purchase-orders'),
		api('/api/inventory?lowStockOnly=false')
	]);
	state.suppliers = suppliers;
	state.purchaseOrders = pos;
	state.inventory = variants;

	if (canManage()) {
		document.getElementById('topbar-actions').innerHTML = `
			<button class="btn btn-outline" id="btn-new-supplier">+ Supplier</button>
			<button class="btn btn-primary" id="btn-new-po">+ Create Purchase Order</button>
		`;
		document.getElementById('btn-new-supplier').addEventListener('click', openSupplierModal);
		document.getElementById('btn-new-po').addEventListener('click', openPoModal);
	}

	document.getElementById('page-content').innerHTML = `
		<div class="card">
			<div class="card-header">
				<h3>Purchase Orders (${pos.length})</h3>
			</div>
			<div class="table-wrap">
				<table>
					<thead>
						<tr><th>PO #</th><th>Supplier</th><th>Items</th><th>Order / Expected</th><th>Status</th><th class="num">Total</th><th>Actions</th></tr>
					</thead>
					<tbody>
						${pos.map(po => `
							<tr>
								<td><strong>${esc(po.poNumber)}</strong></td>
								<td>${esc(po.supplierName)}</td>
								<td>${po.items.map(i => `<div>${esc(i.sku)} × ${i.quantity}</div>`).join('')}</td>
								<td>${esc(po.orderDate)}<div style="font-size:11px;color:var(--text-muted)">Exp: ${esc(po.expectedDate || '—')}</div></td>
								<td>${poBadge(po.status)}</td>
								<td class="num"><strong>${money(po.totalAmount)}</strong></td>
								<td>
									${canManage() && (po.status === 'ORDERED' || po.status === 'DRAFT') ? `
										<div class="toolbar">
											<button class="btn btn-success btn-sm" onclick="receivePo(${po.id})">Receive Stock</button>
											<button class="btn btn-outline btn-sm" onclick="cancelPo(${po.id})">Cancel</button>
										</div>
									` : `<span style="color:var(--text-muted);font-size:12px">${po.receivedDate ? 'Received ' + esc(po.receivedDate) : '—'}</span>`}
								</td>
							</tr>
						`).join('')}
					</tbody>
				</table>
			</div>
		</div>

		<div class="card">
			<div class="card-header">
				<h3>Suppliers Directory (${suppliers.length})</h3>
			</div>
			<div class="table-wrap">
				<table>
					<thead><tr><th>Code</th><th>Supplier Name</th><th>Contact</th><th>Phone</th><th>Payment Terms</th><th>Address</th></tr></thead>
					<tbody>
						${suppliers.map(s => `
							<tr>
								<td><strong>${esc(s.code)}</strong></td>
								<td>${esc(s.name)}</td>
								<td>${esc(s.contactPerson || '—')}</td>
								<td>${esc(s.phone || '—')}</td>
								<td><span class="badge badge-neutral">${esc(s.paymentTerms || 'Net 30')}</span></td>
								<td>${esc(s.address || '—')}</td>
							</tr>
						`).join('')}
					</tbody>
				</table>
			</div>
		</div>
	`;
}

window.receivePo = async function(id) {
	try {
		const po = await api(`/api/purchase-orders/${id}/receive`, { method: 'PATCH' });
		toast(`Received ${po.poNumber} — stock updated automatically!`);
		await renderProcurement();
	} catch (err) { toast(err.message, 'error'); }
};

window.cancelPo = async function(id) {
	try {
		await api(`/api/purchase-orders/${id}/cancel`, { method: 'PATCH' });
		toast('Purchase order cancelled');
		await renderProcurement();
	} catch (err) { toast(err.message, 'error'); }
};

function openSupplierModal() {
	openModal('New Textile / Apparel Supplier', `
		<form id="sup-form" class="form-stack">
			<div class="form-grid">
				<div class="field"><label>Code *</label><input name="code" placeholder="SUP-004" required /></div>
				<div class="field"><label>Supplier Name *</label><input name="name" placeholder="Savar Garments Factory" required /></div>
				<div class="field"><label>Contact Person</label><input name="contactPerson" /></div>
				<div class="field"><label>Phone</label><input name="phone" /></div>
				<div class="field"><label>Email</label><input name="email" type="email" /></div>
				<div class="field"><label>Payment Terms</label><input name="paymentTerms" value="Net 30" /></div>
				<div class="field full"><label>Address</label><input name="address" /></div>
			</div>
			<div class="modal-footer">
				<button type="button" class="btn btn-outline" onclick="closeModal()">Cancel</button>
				<button type="submit" class="btn btn-primary">Create Supplier</button>
			</div>
		</form>
	`);
	document.getElementById('sup-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		try {
			await api('/api/suppliers', { method: 'POST', body: JSON.stringify(Object.fromEntries(new FormData(e.target))) });
			toast('Supplier created');
			closeModal();
			await renderProcurement();
		} catch (err) { toast(err.message, 'error'); }
	});
}

function openPoModal() {
	openModal('Create Purchase Order', `
		<form id="po-form" class="form-stack">
			<div class="form-grid">
				<div class="field">
					<label>Supplier *</label>
					<select name="supplierId" required>
						${state.suppliers.map(s => `<option value="${s.id}">${esc(s.name)}</option>`).join('')}
					</select>
				</div>
				<div class="field"><label>Expected Delivery Date</label><input name="expectedDate" type="date" /></div>
				<div class="field full"><label>Notes</label><input name="notes" placeholder="Batch / restock notes" /></div>
			</div>
			<div>
				<div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:8px">
					<strong style="font-size:13px">Order Line Items</strong>
					<button type="button" class="btn btn-outline btn-sm" id="add-po-line">+ Add Item</button>
				</div>
				<div id="po-lines"></div>
			</div>
			<div class="modal-footer">
				<button type="button" class="btn btn-outline" onclick="closeModal()">Cancel</button>
				<button type="submit" class="btn btn-primary">Create Purchase Order</button>
			</div>
		</form>
	`);

	const linesBox = document.getElementById('po-lines');
	function addPoLine() {
		const row = document.createElement('div');
		row.className = 'line-item-row';
		row.innerHTML = `
			<select class="po-var" required>
				${state.inventory.map(v => `<option value="${v.id}" data-cost="${v.costPrice}">${esc(v.sku)} — ${esc(v.productName)} (${esc(v.size)}/${esc(v.color)})</option>`).join('')}
			</select>
			<input type="number" class="po-qty" min="1" value="20" required />
			<input type="number" class="po-cost" step="0.01" min="0" required />
			<button type="button" class="btn btn-outline btn-sm remove-line">&times;</button>
		`;
		const sel = row.querySelector('.po-var');
		const costInput = row.querySelector('.po-cost');
		const syncCost = () => { costInput.value = sel.selectedOptions[0]?.dataset.cost || 0; };
		sel.addEventListener('change', syncCost);
		syncCost();
		row.querySelector('.remove-line').addEventListener('click', () => {
			if (linesBox.children.length > 1) row.remove();
		});
		linesBox.appendChild(row);
	}
	document.getElementById('add-po-line').addEventListener('click', addPoLine);
	addPoLine();

	document.getElementById('po-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		const fd = Object.fromEntries(new FormData(e.target));
		const items = Array.from(linesBox.querySelectorAll('.line-item-row')).map(r => ({
			variantId: Number(r.querySelector('.po-var').value),
			quantity: Number(r.querySelector('.po-qty').value),
			unitCost: Number(r.querySelector('.po-cost').value)
		}));
		try {
			await api('/api/purchase-orders', {
				method: 'POST',
				body: JSON.stringify({
					supplierId: Number(fd.supplierId),
					expectedDate: fd.expectedDate || null,
					notes: fd.notes,
					items
				})
			});
			toast('Purchase Order created');
			closeModal();
			await renderProcurement();
		} catch (err) { toast(err.message, 'error'); }
	});
}

/* ==================== 5. SALES, POS & CUSTOMERS ==================== */
async function renderSales() {
	const [customers, orders, variants] = await Promise.all([
		api('/api/customers'),
		api('/api/sales-orders'),
		api('/api/inventory?lowStockOnly=false')
	]);
	state.customers = customers;
	state.salesOrders = orders;
	state.inventory = variants;

	document.getElementById('topbar-actions').innerHTML = `
		<button class="btn btn-outline" id="btn-new-customer">+ Customer</button>
		<button class="btn btn-primary" id="btn-new-sale">+ New Sale / Invoice</button>
	`;
	document.getElementById('btn-new-customer').addEventListener('click', openCustomerModal);
	document.getElementById('btn-new-sale').addEventListener('click', openSalesModal);

	drawSalesView();
}

function drawSalesView() {
	const orders = state.salesOrders;
	const customers = state.customers;
	const q = (state.salesSearch || '').trim().toLowerCase();
	const stFilter = state.salesStatusFilter;
	const payFilter = state.salesPaymentFilter;

	const filteredOrders = orders.filter(o => {
		const matchStatus = !stFilter || o.status === stFilter;
		const matchPayment = !payFilter || o.paymentStatus === payFilter;
		const matchQuery = !q ||
			o.invoiceNumber.toLowerCase().includes(q) ||
			o.customerName.toLowerCase().includes(q) ||
			(o.customerPhone || '').toLowerCase().includes(q);
		return matchStatus && matchPayment && matchQuery;
	});

	const countStatus = (s) => orders.filter(o => o.status === s).length;
	const countPay = (p) => orders.filter(o => o.paymentStatus === p).length;
	const isAll = !stFilter && !payFilter;
	const hasAnyFilter = Boolean(stFilter || payFilter || q);

	document.getElementById('page-content').innerHTML = `
		<div class="card">
			<div class="card-header">
				<h3>Sales Orders &amp; Invoices (${filteredOrders.length} / ${orders.length})</h3>
				<div class="toolbar">
					<input id="sales-search" type="search" placeholder="Search invoice, customer, phone..." value="${esc(state.salesSearch)}" style="min-width:220px" />
					<select id="sales-status-filter">
						<option value="">All Order Statuses</option>
						<option value="PENDING" ${stFilter === 'PENDING' ? 'selected' : ''}>PENDING</option>
						<option value="CONFIRMED" ${stFilter === 'CONFIRMED' ? 'selected' : ''}>CONFIRMED</option>
						<option value="SHIPPED" ${stFilter === 'SHIPPED' ? 'selected' : ''}>SHIPPED</option>
						<option value="DELIVERED" ${stFilter === 'DELIVERED' ? 'selected' : ''}>DELIVERED</option>
						<option value="CANCELLED" ${stFilter === 'CANCELLED' ? 'selected' : ''}>CANCELLED</option>
					</select>
					<select id="sales-payment-filter">
						<option value="">All Payments</option>
						<option value="PAID" ${payFilter === 'PAID' ? 'selected' : ''}>PAID</option>
						<option value="UNPAID" ${payFilter === 'UNPAID' ? 'selected' : ''}>UNPAID</option>
					</select>
					${hasAnyFilter ? '<button type="button" class="btn btn-outline btn-sm" id="btn-clear-sales-filter">Clear</button>' : ''}
				</div>
			</div>
			<div class="filter-pills-bar">
				<button type="button" class="filter-pill ${isAll ? 'active' : ''}" data-filter-type="all">All (${orders.length})</button>
				<span class="filter-divider"></span>
				<button type="button" class="filter-pill ${payFilter === 'PAID' && !stFilter ? 'active' : ''}" data-filter-type="payment" data-value="PAID">Paid (${countPay('PAID')})</button>
				<button type="button" class="filter-pill ${payFilter === 'UNPAID' && !stFilter ? 'active' : ''}" data-filter-type="payment" data-value="UNPAID">Unpaid (${countPay('UNPAID')})</button>
				<span class="filter-divider"></span>
				<button type="button" class="filter-pill ${stFilter === 'PENDING' && !payFilter ? 'active' : ''}" data-filter-type="status" data-value="PENDING">Pending (${countStatus('PENDING')})</button>
				<button type="button" class="filter-pill ${stFilter === 'CONFIRMED' && !payFilter ? 'active' : ''}" data-filter-type="status" data-value="CONFIRMED">Confirmed (${countStatus('CONFIRMED')})</button>
				<button type="button" class="filter-pill ${stFilter === 'SHIPPED' && !payFilter ? 'active' : ''}" data-filter-type="status" data-value="SHIPPED">Shipped (${countStatus('SHIPPED')})</button>
				<button type="button" class="filter-pill ${stFilter === 'DELIVERED' && !payFilter ? 'active' : ''}" data-filter-type="status" data-value="DELIVERED">Delivered (${countStatus('DELIVERED')})</button>
				<button type="button" class="filter-pill ${stFilter === 'CANCELLED' && !payFilter ? 'active' : ''}" data-filter-type="status" data-value="CANCELLED">Cancelled (${countStatus('CANCELLED')})</button>
			</div>
			<div class="table-wrap">
				<table>
					<thead>
						<tr><th>Invoice #</th><th>Date</th><th>Customer</th><th>Channel</th><th>Status</th><th>Payment</th><th class="num">Total</th><th>Actions</th></tr>
					</thead>
					<tbody>
						${filteredOrders.length ? filteredOrders.map(o => `
							<tr>
								<td><strong>${esc(o.invoiceNumber)}</strong></td>
								<td>${esc(o.orderDate)}</td>
								<td>${esc(o.customerName)}</td>
								<td><span class="badge ${o.channel === 'WHOLESALE' ? 'badge-purple' : 'badge-info'}">${o.channel}</span></td>
								<td>${orderStatusBadge(o.status)}</td>
								<td>${paymentBadge(o.paymentStatus)}</td>
								<td class="num"><strong>${money(o.totalAmount)}</strong></td>
								<td>
									<button class="btn btn-outline btn-sm" onclick="openOrderDetailModal(${o.id})">Details</button>
								</td>
							</tr>
						`).join('') : '<tr><td colspan="8" style="text-align:center;color:var(--text-muted);padding:24px">No sales orders match the selected filter.</td></tr>'}
					</tbody>
				</table>
			</div>
		</div>

		<div class="card">
			<div class="card-header">
				<h3>Customers Directory (${customers.length})</h3>
			</div>
			<div class="table-wrap">
				<table>
					<thead><tr><th>Code</th><th>Name</th><th>Type</th><th>Phone</th><th>Email</th><th>Address</th></tr></thead>
					<tbody>
						${customers.map(c => `
							<tr>
								<td><strong>${esc(c.code)}</strong></td>
								<td>${esc(c.name)}</td>
								<td><span class="badge ${c.customerType === 'WHOLESALE' ? 'badge-purple' : 'badge-info'}">${c.customerType}</span></td>
								<td>${esc(c.phone || '—')}</td>
								<td>${esc(c.email || '—')}</td>
								<td>${esc(c.address || '—')}</td>
							</tr>
						`).join('')}
					</tbody>
				</table>
			</div>
		</div>
	`;

	document.getElementById('sales-search').addEventListener('input', (e) => {
		state.salesSearch = e.target.value;
		drawSalesView();
	});
	document.getElementById('sales-status-filter').addEventListener('change', (e) => {
		state.salesStatusFilter = e.target.value;
		drawSalesView();
	});
	document.getElementById('sales-payment-filter').addEventListener('change', (e) => {
		state.salesPaymentFilter = e.target.value;
		drawSalesView();
	});
	const clearBtn = document.getElementById('btn-clear-sales-filter');
	if (clearBtn) {
		clearBtn.addEventListener('click', () => {
			state.salesSearch = '';
			state.salesStatusFilter = '';
			state.salesPaymentFilter = '';
			drawSalesView();
		});
	}
	document.querySelectorAll('.filter-pill').forEach(pill => {
		pill.addEventListener('click', () => {
			const type = pill.dataset.filterType;
			if (type === 'all') {
				state.salesStatusFilter = '';
				state.salesPaymentFilter = '';
			} else if (type === 'payment') {
				state.salesPaymentFilter = pill.dataset.value;
				state.salesStatusFilter = '';
			} else if (type === 'status') {
				state.salesStatusFilter = pill.dataset.value;
				state.salesPaymentFilter = '';
			}
			drawSalesView();
		});
	});
}

window.markPaid = async function(id, reopenModal = false) {
	try {
		await api(`/api/sales-orders/${id}/payment`, {
			method: 'PATCH',
			body: JSON.stringify({ paymentStatus: 'PAID' })
		});
		toast('Payment status updated to PAID');
		await renderSales();
		if (reopenModal) openOrderDetailModal(id);
	} catch (err) { toast(err.message, 'error'); }
};

window.updateOrderStatus = async function(id, status) {
	if (status === 'CANCELLED' && !confirm('Mark this order as CANCELLED and restore items to inventory?')) {
		openOrderDetailModal(id);
		return;
	}
	try {
		await api(`/api/sales-orders/${id}/status`, {
			method: 'PATCH',
			body: JSON.stringify({ status })
		});
		toast(`Order status updated to ${status}`);
		await renderSales();
		openOrderDetailModal(id);
	} catch (err) {
		toast(err.message, 'error');
		openOrderDetailModal(id);
	}
};

window.openOrderDetailModal = function(id) {
	const o = state.salesOrders.find(x => x.id === id);
	if (!o) return;
	const isPaid = o.paymentStatus === 'PAID';
	const statuses = isPaid
		? ['PENDING', 'CONFIRMED', 'SHIPPED', 'DELIVERED']
		: ['PENDING', 'CONFIRMED', 'SHIPPED', 'DELIVERED', 'CANCELLED'];
	openModal(`Order Details — ${o.invoiceNumber}`, `
		<div class="order-action-bar">
			<div class="order-status-control">
				<label for="detail-order-status">Order Status</label>
				<div class="toolbar">
					<select id="detail-order-status">
						${statuses.map(s => `<option value="${s}" ${o.status === s ? 'selected' : ''}>${s}</option>`).join('')}
					</select>
					<button type="button" class="btn btn-primary btn-sm" id="btn-save-order-status">Update Status</button>
				</div>
				${isPaid ? '<span class="field-hint">Order is PAID — cancellation is not allowed.</span>' : ''}
			</div>
			<div class="order-payment-control">
				<label>Payment</label>
				<div>
					${isPaid
						? '<span class="badge badge-success" style="padding:7px 12px;font-size:12px">✓ Paid</span>'
						: o.status === 'CANCELLED'
							? '<span class="badge badge-neutral" style="padding:7px 12px;font-size:12px">Order Cancelled</span>'
							: `<button type="button" class="btn btn-success btn-sm" id="btn-detail-mark-paid">✓ Mark as Paid</button>`}
				</div>
			</div>
		</div>

		<div class="invoice-box" id="printable-invoice">
			<div class="invoice-top">
				<div>
					<h2 style="font-size:18px">LoomTrack Clothing ERP</h2>
					<div style="font-size:12px;color:var(--text-muted)">Retail &amp; Wholesale Apparel Division</div>
				</div>
				<div style="text-align:right">
					<div style="font-weight:800;font-size:15px">${esc(o.invoiceNumber)}</div>
					<div style="font-size:12px;color:var(--text-muted)">Date: ${esc(o.orderDate)} · Method: ${esc(o.paymentMethod)}</div>
					<div style="margin-top:6px;display:flex;gap:6px;justify-content:flex-end">
						${orderStatusBadge(o.status)}
						${paymentBadge(o.paymentStatus)}
					</div>
				</div>
			</div>
			<div style="margin-bottom:14px;font-size:13px">
				<strong>Customer:</strong> ${esc(o.customerName)} <span class="badge ${o.channel === 'WHOLESALE' ? 'badge-purple' : 'badge-info'}" style="margin-left:4px">${esc(o.channel)}</span><br/>
				<span style="color:var(--text-muted)">${esc(o.customerPhone || '—')}${o.customerAddress ? ' · ' + esc(o.customerAddress) : ''}</span>
				${o.paymentProvider || o.transactionId ? `
					<div style="margin-top:8px;padding:8px 10px;border-radius:8px;background:#f8fafc;border:1px solid var(--border);font-size:12px">
						<strong>Payment Gateway:</strong> ${esc(o.paymentProvider || o.paymentMethod)}
						${o.merchantAccountNumber ? ` · <strong>Merchant A/C:</strong> ${esc(o.merchantAccountNumber)}` : ''}
						${o.transactionId ? ` · <strong>TrxID:</strong> <code>${esc(o.transactionId)}</code>` : ''}
					</div>
				` : ''}
				${o.notes ? `<div style="margin-top:4px;font-size:12px;color:var(--text-muted)"><strong>Note:</strong> ${esc(o.notes)}</div>` : ''}
			</div>
			<table>
				<thead><tr><th>SKU</th><th>Item</th><th class="num">Qty</th><th class="num">Unit Price</th><th class="num">Total</th></tr></thead>
				<tbody>
					${o.items.map(i => `
						<tr>
							<td>${esc(i.sku)}</td>
							<td>${esc(i.productName)} (${esc(i.size)}/${esc(i.color)})</td>
							<td class="num">${i.quantity}</td>
							<td class="num">${money(i.unitPrice)}</td>
							<td class="num">${money(i.lineTotal)}</td>
						</tr>
					`).join('')}
				</tbody>
			</table>
			<div class="invoice-totals">
				<div><span>Subtotal</span><span>${money(o.subtotal)}</span></div>
				<div><span>Discount</span><span>-${money(o.discountAmount)}</span></div>
				<div><span>VAT / Tax</span><span>${money(o.taxAmount)}</span></div>
				<div class="grand"><span>Grand Total</span><span>${money(o.totalAmount)}</span></div>
			</div>
		</div>
		<div class="modal-footer">
			<button type="button" class="btn btn-outline" onclick="closeModal()">Close</button>
			<button type="button" class="btn btn-primary" onclick="window.print()">🖨️ Print Invoice</button>
		</div>
	`);

	document.getElementById('btn-save-order-status').addEventListener('click', () => {
		const nextStatus = document.getElementById('detail-order-status').value;
		updateOrderStatus(o.id, nextStatus);
	});
	const paidBtn = document.getElementById('btn-detail-mark-paid');
	if (paidBtn) {
		paidBtn.addEventListener('click', () => markPaid(o.id, true));
	}
};

window.viewInvoice = window.openOrderDetailModal;

function openCustomerModal() {
	openModal('New Retail / Wholesale Customer', `
		<form id="cus-form" class="form-stack">
			<div class="form-grid">
				<div class="field"><label>Code *</label><input name="code" placeholder="CUS-W03" required /></div>
				<div class="field"><label>Name *</label><input name="name" placeholder="Sylhet Boutique House" required /></div>
				<div class="field">
					<label>Customer Type *</label>
					<select name="customerType">
						<option value="RETAIL">RETAIL</option>
						<option value="WHOLESALE">WHOLESALE</option>
					</select>
				</div>
				<div class="field"><label>Phone</label><input name="phone" /></div>
				<div class="field"><label>Email</label><input name="email" type="email" /></div>
				<div class="field"><label>BIN / Tax ID</label><input name="taxId" /></div>
				<div class="field full"><label>Address</label><input name="address" /></div>
			</div>
			<div class="modal-footer">
				<button type="button" class="btn btn-outline" onclick="closeModal()">Cancel</button>
				<button type="submit" class="btn btn-primary">Save Customer</button>
			</div>
		</form>
	`);
	document.getElementById('cus-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		try {
			await api('/api/customers', { method: 'POST', body: JSON.stringify(Object.fromEntries(new FormData(e.target))) });
			toast('Customer added');
			closeModal();
			await renderSales();
		} catch (err) { toast(err.message, 'error'); }
	});
}

function openSalesModal() {
	openModal('Create Sale / Invoice (Auto Retail & Wholesale Pricing)', `
		<form id="sale-form" class="form-stack">
			<div class="form-grid">
				<div class="field">
					<label>Customer *</label>
					<select name="customerId" id="sale-customer" required>
						${state.customers.map(c => `<option value="${c.id}" data-type="${c.customerType}">${esc(c.name)} (${c.customerType})</option>`).join('')}
					</select>
				</div>
				<div class="field">
					<label>Channel *</label>
					<select name="channel" id="sale-channel">
						<option value="RETAIL">RETAIL (Retail Pricing)</option>
						<option value="WHOLESALE">WHOLESALE (Wholesale Pricing)</option>
					</select>
				</div>
				<div class="field">
					<label>Payment Status</label>
					<select name="paymentStatus">
						<option value="PAID">PAID</option>
						<option value="UNPAID">UNPAID</option>
					</select>
				</div>
				<div class="field">
					<label>Payment Method</label>
					<select name="paymentMethod">
						<option value="CASH">CASH</option>
						<option value="CARD">CARD</option>
						<option value="MOBILE_BANKING">MOBILE_BANKING</option>
						<option value="BANK_TRANSFER">BANK_TRANSFER</option>
					</select>
				</div>
				<div class="field"><label>Discount (BDT)</label><input name="discountAmount" id="sale-discount" type="number" step="0.01" min="0" value="0" /></div>
				<div class="field"><label>VAT / Tax (%)</label><input name="taxRatePercent" id="sale-tax" type="number" step="0.1" min="0" value="5" /></div>
			</div>
			<div>
				<div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:8px">
					<strong style="font-size:13px">Garment Line Items</strong>
					<button type="button" class="btn btn-outline btn-sm" id="add-sale-line">+ Add SKU</button>
				</div>
				<div id="sale-lines"></div>
			</div>
			<div id="sale-live-total" style="text-align:right;font-weight:700;font-size:15px"></div>
			<div class="field"><label>Notes</label><input name="notes" placeholder="Delivery or showroom note" /></div>
			<div class="modal-footer">
				<button type="button" class="btn btn-outline" onclick="closeModal()">Cancel</button>
				<button type="submit" class="btn btn-primary">Confirm Sale &amp; Generate Invoice</button>
			</div>
		</form>
	`);

	const cusSel = document.getElementById('sale-customer');
	const chanSel = document.getElementById('sale-channel');
	const linesBox = document.getElementById('sale-lines');
	const liveTotal = document.getElementById('sale-live-total');

	function syncChannelFromCustomer() {
		const type = cusSel.selectedOptions[0]?.dataset.type || 'RETAIL';
		chanSel.value = type;
		updateAllLinePrices();
	}

	function updateAllLinePrices() {
		const ch = chanSel.value;
		linesBox.querySelectorAll('.line-item-row').forEach(r => {
			const sel = r.querySelector('.sale-var');
			const opt = sel.selectedOptions[0];
			if (opt) {
				r.querySelector('.sale-price').value = ch === 'WHOLESALE' ? opt.dataset.wholesale : opt.dataset.retail;
			}
		});
		recalcTotal();
	}

	function recalcTotal() {
		let sub = 0;
		linesBox.querySelectorAll('.line-item-row').forEach(r => {
			const q = Number(r.querySelector('.sale-qty').value || 0);
			const p = Number(r.querySelector('.sale-price').value || 0);
			sub += q * p;
		});
		const disc = Number(document.getElementById('sale-discount').value || 0);
		const taxPct = Number(document.getElementById('sale-tax').value || 0);
		const taxable = Math.max(0, sub - disc);
		const total = taxable + (taxable * taxPct / 100);
		liveTotal.textContent = `Estimated Total: ${money(total)}`;
	}

	function addSaleLine() {
		const row = document.createElement('div');
		row.className = 'line-item-row';
		row.innerHTML = `
			<select class="sale-var" required>
				${state.inventory.filter(v => v.stockQuantity > 0).map(v => `
					<option value="${v.id}" data-retail="${v.retailPrice}" data-wholesale="${v.wholesalePrice}">
						${esc(v.sku)} — ${esc(v.productName)} (${esc(v.size)}/${esc(v.color)}) [Avail: ${v.stockQuantity}]
					</option>
				`).join('')}
			</select>
			<input type="number" class="sale-qty" min="1" value="1" required />
			<input type="number" class="sale-price" step="0.01" min="0" required />
			<button type="button" class="btn btn-outline btn-sm remove-line">&times;</button>
		`;
		const sel = row.querySelector('.sale-var');
		const priceEl = row.querySelector('.sale-price');
		const applyPrice = () => {
			const opt = sel.selectedOptions[0];
			if (opt) priceEl.value = chanSel.value === 'WHOLESALE' ? opt.dataset.wholesale : opt.dataset.retail;
			recalcTotal();
		};
		sel.addEventListener('change', applyPrice);
		row.querySelector('.sale-qty').addEventListener('input', recalcTotal);
		priceEl.addEventListener('input', recalcTotal);
		row.querySelector('.remove-line').addEventListener('click', () => {
			if (linesBox.children.length > 1) { row.remove(); recalcTotal(); }
		});
		linesBox.appendChild(row);
		applyPrice();
	}

	cusSel.addEventListener('change', syncChannelFromCustomer);
	chanSel.addEventListener('change', updateAllLinePrices);
	document.getElementById('sale-discount').addEventListener('input', recalcTotal);
	document.getElementById('sale-tax').addEventListener('input', recalcTotal);
	document.getElementById('add-sale-line').addEventListener('click', addSaleLine);

	syncChannelFromCustomer();
	addSaleLine();

	document.getElementById('sale-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		const fd = Object.fromEntries(new FormData(e.target));
		const items = Array.from(linesBox.querySelectorAll('.line-item-row')).map(r => ({
			variantId: Number(r.querySelector('.sale-var').value),
			quantity: Number(r.querySelector('.sale-qty').value),
			unitPrice: Number(r.querySelector('.sale-price').value)
		}));
		try {
			const created = await api('/api/sales-orders', {
				method: 'POST',
				body: JSON.stringify({
					customerId: Number(fd.customerId),
					channel: fd.channel,
					paymentStatus: fd.paymentStatus,
					paymentMethod: fd.paymentMethod,
					discountAmount: Number(fd.discountAmount || 0),
					taxRatePercent: Number(fd.taxRatePercent || 0),
					notes: fd.notes,
					items
				})
			});
			toast(`Invoice ${created.invoiceNumber} created & stock deducted!`);
			closeModal();
			await renderSales();
		} catch (err) { toast(err.message, 'error'); }
	});
}

/* ==================== 6. PAYMENT GATEWAYS & MERCHANT ACCOUNTS ==================== */
async function renderPayments() {
	const accounts = await api('/api/payment-accounts');
	state.paymentAccounts = accounts;

	if (canManage()) {
		document.getElementById('topbar-actions').innerHTML = `
			<button class="btn btn-primary" id="btn-new-payment-account">+ Add Payment Gateway / Account</button>
		`;
		document.getElementById('btn-new-payment-account').addEventListener('click', () => openPaymentAccountModal());
	}

	document.getElementById('page-content').innerHTML = `
		<div class="card">
			<div class="card-header">
				<div>
					<h3>Configured MFS, Bank &amp; Merchant Accounts (${accounts.length})</h3>
					<div style="font-size:12px;color:var(--text-muted);margin-top:2px">
						Active accounts added here appear automatically on the Client Storefront (<code>/shop</code>) Online Payment checkout.
					</div>
				</div>
			</div>
			<div class="table-wrap">
				<table>
					<thead>
						<tr>
							<th>Type</th><th>Provider / Bank</th><th>Account / Merchant Name</th><th>Account Number</th><th>Branch / Info</th><th>Status</th>${canManage() ? '<th>Actions</th>' : ''}
						</tr>
					</thead>
					<tbody>
						${accounts.length ? accounts.map(a => `
							<tr>
								<td><span class="badge ${a.accountType === 'MFS' ? 'badge-purple' : a.accountType === 'BANK' ? 'badge-info' : 'badge-warning'}">${esc(a.accountType)}</span></td>
								<td><strong>${esc(a.providerName)}</strong></td>
								<td>${esc(a.accountName)}</td>
								<td><code>${esc(a.accountNumber)}</code></td>
								<td>
									<div>${esc(a.branchOrRouting || '—')}</div>
									${a.instructions ? `<div style="font-size:11px;color:var(--text-muted)">${esc(a.instructions)}</div>` : ''}
								</td>
								<td>${a.active ? '<span class="badge badge-success">Active</span>' : '<span class="badge badge-danger">Disabled</span>'}</td>
								${canManage() ? `
									<td>
										<div class="toolbar">
											<button class="btn btn-outline btn-sm" onclick="openPaymentAccountModal(${a.id})">Edit</button>
											<button class="btn btn-outline btn-sm" onclick="togglePaymentAccount(${a.id}, ${!a.active})">${a.active ? 'Disable' : 'Enable'}</button>
											${isAdmin() ? `<button class="btn btn-outline btn-sm" style="color:var(--danger)" onclick="deletePaymentAccount(${a.id})">Delete</button>` : ''}
										</div>
									</td>
								` : ''}
							</tr>
						`).join('') : `<tr><td colspan="${canManage() ? 7 : 6}" style="text-align:center;color:var(--text-muted);padding:24px">No payment accounts added yet.</td></tr>`}
					</tbody>
				</table>
			</div>
		</div>
	`;
}

window.openPaymentAccountModal = function(editId = null) {
	const existing = editId ? state.paymentAccounts.find(a => a.id === editId) : null;
	openModal(existing ? `Edit Payment Account — ${existing.providerName}` : 'Add MFS / Bank / Merchant Account', `
		<form id="pay-acc-form" class="form-stack">
			<div class="form-grid">
				<div class="field">
					<label>Account Type *</label>
					<select name="accountType" required>
						<option value="MFS" ${existing?.accountType === 'MFS' ? 'selected' : ''}>MFS (bKash / Nagad / Rocket / Upay)</option>
						<option value="BANK" ${existing?.accountType === 'BANK' ? 'selected' : ''}>Bank Account</option>
						<option value="MERCHANT" ${existing?.accountType === 'MERCHANT' ? 'selected' : ''}>Merchant Account</option>
					</select>
				</div>
				<div class="field"><label>Provider / Bank Name *</label><input name="providerName" value="${esc(existing?.providerName || '')}" placeholder="e.g. bKash Merchant / Dutch-Bangla Bank" required /></div>
				<div class="field"><label>Account Holder / Merchant Name *</label><input name="accountName" value="${esc(existing?.accountName || '')}" placeholder="e.g. LoomTrack Studio" required /></div>
				<div class="field"><label>Account / Merchant Number *</label><input name="accountNumber" value="${esc(existing?.accountNumber || '')}" placeholder="e.g. 01711-000111 or Bank A/C No" required /></div>
				<div class="field full"><label>Branch / Routing / Type Note</label><input name="branchOrRouting" value="${esc(existing?.branchOrRouting || '')}" placeholder="e.g. Merchant Pay or Gulshan Branch · Routing 123456" /></div>
				<div class="field full"><label>Checkout Instructions for Customer</label><input name="instructions" value="${esc(existing?.instructions || '')}" placeholder="e.g. Send payment to this merchant number and enter TrxID below" /></div>
			</div>
			<div class="modal-footer">
				<button type="button" class="btn btn-outline" onclick="closeModal()">Cancel</button>
				<button type="submit" class="btn btn-primary">${existing ? 'Save Changes' : 'Add Payment Account'}</button>
			</div>
		</form>
	`);
	document.getElementById('pay-acc-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		const fd = Object.fromEntries(new FormData(e.target));
		try {
			await api(existing ? `/api/payment-accounts/${existing.id}` : '/api/payment-accounts', {
				method: existing ? 'PUT' : 'POST',
				body: JSON.stringify({
					accountType: fd.accountType,
					providerName: fd.providerName,
					accountName: fd.accountName,
					accountNumber: fd.accountNumber,
					branchOrRouting: fd.branchOrRouting,
					instructions: fd.instructions,
					active: existing ? existing.active : true
				})
			});
			toast(existing ? 'Payment account updated!' : 'Payment account added — live on Client Checkout!');
			closeModal();
			await renderPayments();
		} catch (err) { toast(err.message, 'error'); }
	});
};

window.togglePaymentAccount = async function(id, active) {
	try {
		await api(`/api/payment-accounts/${id}/status`, { method: 'PATCH', body: JSON.stringify({ active }) });
		toast(active ? 'Payment account enabled' : 'Payment account disabled');
		await renderPayments();
	} catch (err) { toast(err.message, 'error'); }
};

window.deletePaymentAccount = async function(id) {
	if (!confirm('Remove this payment account from checkout options?')) return;
	try {
		await api(`/api/payment-accounts/${id}`, { method: 'DELETE' });
		toast('Payment account removed');
		await renderPayments();
	} catch (err) { toast(err.message, 'error'); }
};

/* ==================== 7. USERS & ROLES (ADMIN) ==================== */
async function renderUsers() {
	const users = await api('/api/users');
	state.users = users;

	document.getElementById('topbar-actions').innerHTML = `
		<button class="btn btn-primary" id="btn-new-user">+ Add ERP User</button>
	`;
	document.getElementById('btn-new-user').addEventListener('click', openUserModal);

	document.getElementById('page-content').innerHTML = `
		<div class="card">
			<div class="card-header">
				<h3>ERP Accounts &amp; Role Access (${users.length})</h3>
			</div>
			<div class="table-wrap">
				<table>
					<thead><tr><th>Username</th><th>Full Name</th><th>Email</th><th>Role</th><th>Status</th><th>Action</th></tr></thead>
					<tbody>
						${users.map(u => `
							<tr>
								<td><strong>${esc(u.username)}</strong></td>
								<td>${esc(u.fullName)}</td>
								<td>${esc(u.email)}</td>
								<td><span class="badge badge-purple">${u.role}</span></td>
								<td>${u.active ? '<span class="badge badge-success">Active</span>' : '<span class="badge badge-danger">Disabled</span>'}</td>
								<td>
									<button class="btn btn-outline btn-sm" onclick="toggleUser(${u.id}, ${!u.active})">
										${u.active ? 'Deactivate' : 'Activate'}
									</button>
								</td>
							</tr>
						`).join('')}
					</tbody>
				</table>
			</div>
		</div>
	`;
}

window.toggleUser = async function(id, active) {
	try {
		await api(`/api/users/${id}/status`, { method: 'PATCH', body: JSON.stringify({ active }) });
		toast('User status updated');
		await renderUsers();
	} catch (err) { toast(err.message, 'error'); }
};

function openUserModal() {
	openModal('Create ERP User', `
		<form id="user-form" class="form-stack">
			<div class="form-grid">
				<div class="field"><label>Username *</label><input name="username" required minlength="3" /></div>
				<div class="field"><label>Full Name *</label><input name="fullName" required /></div>
				<div class="field"><label>Email *</label><input name="email" type="email" required /></div>
				<div class="field"><label>Password *</label><input name="password" type="password" required minlength="6" /></div>
				<div class="field full">
					<label>Role *</label>
					<select name="role">
						<option value="STAFF">STAFF — Sales &amp; Read Access</option>
						<option value="MANAGER">MANAGER — Catalog, Inventory &amp; Procurement</option>
						<option value="ADMIN">ADMIN — Full System &amp; User Access</option>
					</select>
				</div>
			</div>
			<div class="modal-footer">
				<button type="button" class="btn btn-outline" onclick="closeModal()">Cancel</button>
				<button type="submit" class="btn btn-primary">Create User</button>
			</div>
		</form>
	`);
	document.getElementById('user-form').addEventListener('submit', async (e) => {
		e.preventDefault();
		try {
			await api('/api/users', { method: 'POST', body: JSON.stringify(Object.fromEntries(new FormData(e.target))) });
			toast('User created');
			closeModal();
			await renderUsers();
		} catch (err) { toast(err.message, 'error'); }
	});
}

/* Badges */
function orderStatusBadge(status) {
	if (status === 'PENDING') return '<span class="badge badge-warning">PENDING</span>';
	if (status === 'CONFIRMED') return '<span class="badge badge-info">CONFIRMED</span>';
	if (status === 'SHIPPED') return '<span class="badge badge-purple">SHIPPED</span>';
	if (status === 'DELIVERED') return '<span class="badge badge-success">DELIVERED</span>';
	if (status === 'CANCELLED') return '<span class="badge badge-danger">CANCELLED</span>';
	return `<span class="badge badge-neutral">${esc(status)}</span>`;
}

function paymentBadge(status) {
	if (status === 'PAID') return '<span class="badge badge-success">PAID</span>';
	return '<span class="badge badge-danger">UNPAID</span>';
}

function poBadge(status) {
	if (status === 'RECEIVED') return '<span class="badge badge-success">RECEIVED</span>';
	if (status === 'ORDERED') return '<span class="badge badge-info">ORDERED</span>';
	if (status === 'CANCELLED') return '<span class="badge badge-danger">CANCELLED</span>';
	return '<span class="badge badge-neutral">' + esc(status) + '</span>';
}

function movementBadge(type) {
	if (type === 'PURCHASE_IN') return '<span class="badge badge-success">PURCHASE IN</span>';
	if (type === 'SALE_OUT') return '<span class="badge badge-purple">SALE OUT</span>';
	if (type === 'RETURN_IN') return '<span class="badge badge-info">RETURN IN</span>';
	return '<span class="badge badge-warning">ADJUSTMENT</span>';
}

/* Boot */
(async function init() {
	try {
		const user = await api('/api/auth/me');
		showApp(user);
	} catch (_) {
		showLogin();
	}
})();

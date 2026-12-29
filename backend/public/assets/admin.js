(function () {
  const TOKEN_KEY = 'kuhadala_admin_tokens';
  let tokens = JSON.parse(localStorage.getItem(TOKEN_KEY) || 'null');
  let currentTab = 'dashboard';
  let cachedAreas = [];

  const loginView = document.getElementById('login-view');
  const appView = document.getElementById('app-view');
  const loginForm = document.getElementById('login-form');
  const loginError = document.getElementById('login-error');
  const adminName = document.getElementById('admin-name');
  const content = document.getElementById('content');
  const globalAlert = document.getElementById('global-alert');
  const modalRoot = document.getElementById('modal-root');
  const modalTitle = document.getElementById('modal-title');
  const modalBody = document.getElementById('modal-body');

  function esc(v) {
    return String(v ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function peso(c) {
    const n = Number(c || 0);
    const sign = n < 0 ? '-' : '';
    const abs = Math.abs(n);
    return `${sign}₱${Math.floor(abs / 100).toLocaleString('en-PH')}.${String(abs % 100).padStart(2, '0')}`;
  }

  function toCentavos(pesoStr) {
    const n = Number(pesoStr);
    if (!Number.isFinite(n) || n < 0) return null;
    return Math.round(n * 100);
  }

  function pct(bps) {
    return `${(Number(bps || 0) / 100).toFixed(bps % 100 === 0 ? 0 : 2)}%`;
  }

  function fmtDate(iso) {
    if (!iso) return '—';
    return new Date(iso).toLocaleString('en-PH', { timeZone: 'Asia/Manila', dateStyle: 'short', timeStyle: 'short' });
  }

  function setTokens(t) {
    tokens = t;
    if (t) localStorage.setItem(TOKEN_KEY, JSON.stringify(t));
    else localStorage.removeItem(TOKEN_KEY);
  }

  function flash(msg, kind = 'success') {
    globalAlert.textContent = msg;
    globalAlert.className = 'alert alert-' + kind;
    setTimeout(() => {
      if (globalAlert.textContent === msg) globalAlert.className = 'alert hidden';
    }, 6000);
  }

  function openModal(title, html, onReady) {
    modalTitle.textContent = title;
    modalBody.innerHTML = html;
    modalRoot.classList.remove('hidden');
    if (onReady) onReady(modalBody);
  }

  function closeModal() {
    modalRoot.classList.add('hidden');
    modalBody.innerHTML = '';
  }
  document.getElementById('modal-close').addEventListener('click', closeModal);
  modalRoot.addEventListener('click', (e) => {
    if (e.target === modalRoot) closeModal();
  });

  function showTempPasswordModal(title, email, password, opts = {}) {
    const emailStatus = typeof opts === 'string' ? null : opts.emailStatus;
    const storeName = typeof opts === 'string' ? '' : opts.storeName || '';
    const subject = storeName ? `Welcome to Kuhadala, ${storeName}!` : 'Your Kuhadala account credentials';
    const message = [
      storeName ? `Welcome to Kuhadala! Your store "${storeName}" is approved.` : 'Your Kuhadala account is ready.',
      '',
      'Log in to the Kuhadala Android app with:',
      `Email: ${email}`,
      `Temporary password: ${password}`,
      '',
      'Please change your password after logging in (Profile → Change password).',
    ].join('\n');
    const mailto = `mailto:${encodeURIComponent(email)}?subject=${encodeURIComponent(subject)}&body=${encodeURIComponent(message)}`;
    const statusHtml = emailStatus?.sent
      ? `<div class="alert alert-success">Credentials were automatically emailed to <strong>${esc(email)}</strong>.</div>`
      : emailStatus?.error
        ? `<div class="alert alert-error">Auto-email failed (${esc(emailStatus.error)}). Share the credentials manually below.</div>`
        : `<div class="alert alert-warn">Auto-email is not configured yet (set <code>RESEND_API_KEY</code> in .env). Share the credentials below via Email or Messenger:</div>`;

    openModal(
      title,
      `${statusHtml}
       <p style="margin:0 0 6px;">Account: <strong>${esc(email)}</strong></p>
       <p class="muted" style="margin:0;">Temporary password (shown once):</p>
       <div class="code-box">${esc(password)}</div>
       <div class="field">
         <label>Ready-to-send message (for Messenger, SMS, or Email)</label>
         <textarea id="share-msg" rows="6" readonly>${esc(message)}</textarea>
       </div>
       <div class="actions" style="margin-top:10px;">
         <button type="button" id="copy-msg-btn">Copy message</button>
         <a href="${mailto}" class="btn btn-secondary">Open in Email app</a>
         <button type="button" id="copy-pw-btn" class="btn-secondary">Copy password</button>
         <button type="button" id="done-modal" class="btn-secondary">Done</button>
       </div>`,
      (el) => {
        el.querySelector('#copy-msg-btn').addEventListener('click', async () => {
          await navigator.clipboard.writeText(message).catch(() => {});
          flash('Welcome message copied — paste it in Messenger, SMS, or Email!');
        });
        el.querySelector('#copy-pw-btn').addEventListener('click', async () => {
          await navigator.clipboard.writeText(password).catch(() => {});
          flash('Temporary password copied');
        });
        el.querySelector('#done-modal').addEventListener('click', closeModal);
      },
    );
  }

  async function api(path, opts = {}, retry = true) {
    const headers = { ...(opts.headers || {}) };
    if (opts.body !== undefined) headers['Content-Type'] = 'application/json';
    if (tokens?.accessToken) headers['Authorization'] = `Bearer ${tokens.accessToken}`;
    const res = await fetch('/api/v1' + path, {
      method: opts.method || 'GET',
      headers,
      body: opts.body !== undefined ? JSON.stringify(opts.body) : undefined,
    });
    if (res.status === 401 && retry && tokens?.refreshToken) {
      const r = await fetch('/api/v1/auth/refresh', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken: tokens.refreshToken }),
      });
      if (r.ok) {
        const refreshed = await r.json();
        setTokens(refreshed.tokens);
        return api(path, opts, false);
      }
      logout();
      throw new Error('Session expired');
    }
    if (res.status === 204) return null;
    const data = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(data?.error?.message || `Request failed (${res.status})`);
    return data;
  }

  function logout() {
    if (tokens?.refreshToken) {
      fetch('/api/v1/auth/logout', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken: tokens.refreshToken }),
      }).catch(() => {});
    }
    setTokens(null);
    appView.classList.add('hidden');
    loginView.classList.remove('hidden');
  }
  document.getElementById('logout-btn').addEventListener('click', logout);

  loginForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    loginError.className = 'alert alert-error hidden';
    const email = document.getElementById('login-email').value;
    const password = document.getElementById('login-password').value;
    try {
      const res = await fetch('/api/v1/auth/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email, password }),
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data?.error?.message || 'Login failed');
      if (data.user.role !== 'ADMIN') throw new Error('This panel is for ADMIN accounts only.');
      setTokens(data.tokens);
      await startApp(data.user);
    } catch (err) {
      loginError.textContent = err.message;
      loginError.className = 'alert alert-error';
    }
  });

  async function startApp(user) {
    adminName.textContent = user.fullName;
    loginView.classList.add('hidden');
    appView.classList.remove('hidden');
    const areas = await api('/admin/service-areas').catch(() => ({ items: [] }));
    cachedAreas = areas.items || [];
    await loadTab(currentTab);
  }

  document.getElementById('nav').addEventListener('click', (e) => {
    const btn = e.target.closest('button[data-tab]');
    if (!btn) return;
    currentTab = btn.dataset.tab;
    for (const b of document.querySelectorAll('.nav-btn')) b.classList.toggle('active', b === btn);
    loadTab(currentTab);
  });

  async function loadTab(tab) {
    content.innerHTML = '<div class="card"><p class="muted">Loading…</p></div>';
    try {
      if (tab === 'dashboard') await renderDashboard();
      else if (tab === 'partners') await renderPartners();
      else if (tab === 'stores') await renderStores();
      else if (tab === 'users') await renderUsers();
      else if (tab === 'areas') await renderAreas();
      else if (tab === 'orders') await renderOrders();
      else if (tab === 'pabili') await renderPabili();
      else if (tab === 'cash') await renderCash();
      else if (tab === 'reports') await renderReportsAndSettings();
    } catch (err) {
      content.innerHTML = `<div class="alert alert-error">${esc(err.message)}</div>`;
    }
  }

  // -------------------------------------------------------------------------
  // Dashboard
  // -------------------------------------------------------------------------
  async function renderDashboard() {
    const d = await api('/admin/dashboard');
    content.innerHTML = `
      <div class="grid-4" style="margin-bottom:16px;">
        <div class="stat-card">
          <div class="stat-label">Kuhadala revenue today</div>
          <div class="stat-value">${peso(d.today.platformRevenueCentavos)}</div>
          <div class="stat-sub">Commission ${peso(d.today.commissionCentavos)} · Fees ${peso(d.today.platformFeeCentavos)}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">Delivered today</div>
          <div class="stat-value">${d.today.deliveredCount}</div>
          <div class="stat-sub">GMV ${peso(d.today.gmvCentavos)} · Failed ${d.today.failedCount}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">Rider cash owed</div>
          <div class="stat-value">${peso(d.totalOwedByRidersCentavos)}</div>
          <div class="stat-sub">Riders: ${d.riders.available} free · ${d.riders.busy} busy</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">Pending partner requests</div>
          <div class="stat-value">${d.pendingPartnerApplications}</div>
          <div class="stat-sub">Stores: ${d.stores.open} open / ${d.stores.participating} active</div>
        </div>
      </div>
      <div class="card">
        <h2>Active orders right now</h2>
        <div class="grid-4">
          ${Object.entries(d.activeByStatus)
            .map(([k, v]) => `<div class="stat-card" style="background:var(--canvas);"><div class="stat-label">${esc(k.replace(/_/g, ' '))}</div><div class="stat-value">${v}</div></div>`)
            .join('')}
        </div>
      </div>`;
  }

  // -------------------------------------------------------------------------
  // Partner applications
  // -------------------------------------------------------------------------
  async function renderPartners() {
    const data = await api('/admin/partner-applications');
    const items = data.items || [];
    content.innerHTML = `
      <div class="card">
        <div class="toolbar">
          <h2>Partner requests</h2>
          <a href="/partner" target="_blank" class="btn btn-sm btn-secondary">Open public form</a>
        </div>
        ${
          items.length === 0
            ? '<p class="muted">No partner applications yet. Share <code>/partner</code> with local stores.</p>'
            : `<div class="table-wrap"><table>
                <thead><tr><th>Store</th><th>Owner</th><th>Location</th><th>Status</th><th>Submitted</th><th>Actions</th></tr></thead>
                <tbody>
                  ${items
                    .map(
                      (a) => `<tr>
                        <td><strong>${esc(a.storeName)}</strong><div class="muted">${esc(a.description || '')}</div></td>
                        <td>${esc(a.ownerName)}<div class="muted">${esc(a.email)} · ${esc(a.phone)}</div></td>
                        <td>${esc(a.addressLine)}${a.barangay ? `<div class="muted">Brgy. ${esc(a.barangay)}</div>` : ''}</td>
                        <td><span class="pill ${a.status === 'PENDING' ? 'pill-amber' : a.status === 'APPROVED' ? 'pill-green' : 'pill-red'}">${esc(a.status)}</span>
                            ${a.reviewNote ? `<div class="muted">${esc(a.reviewNote)}</div>` : ''}</td>
                        <td>${fmtDate(a.createdAt)}</td>
                        <td class="actions">
                          ${
                            a.status === 'PENDING'
                              ? `<button class="btn-sm" data-approve="${a.id}">Approve</button>
                                 <button class="btn-sm btn-danger" data-reject="${a.id}">Reject</button>`
                              : '<span class="muted">Reviewed</span>'
                          }
                        </td>
                      </tr>`,
                    )
                    .join('')}
                </tbody>
              </table></div>`
        }
      </div>`;

    content.querySelectorAll('[data-approve]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const app = items.find((x) => x.id === btn.dataset.approve);
        openModal(
          `Approve ${app.storeName}`,
          `<form id="approve-form">
            <div class="field">
              <label>Service area (Barangay)</label>
              <select name="serviceAreaId">
                ${cachedAreas.map((ar) => `<option value="${ar.id}" ${ar.id === app.serviceAreaId ? 'selected' : ''}>Brgy. ${esc(ar.barangay)}, ${esc(ar.municipality)}</option>`).join('')}
              </select>
            </div>
            <div class="grid-2">
              <div class="field"><label>Custom commission % (blank = default)</label><input name="commissionPct" type="number" step="0.5" min="0" max="50" /></div>
              <div class="field"><label>Promo free until (YYYY-MM-DD)</label><input name="commissionFreeUntil" type="date" /></div>
            </div>
            <div class="field"><label>Review note (optional)</label><input name="reviewNote" placeholder="Approved for pilot" /></div>
            <button type="submit">Approve &amp; create store account</button>
          </form>`,
          (el) => {
            el.querySelector('#approve-form').addEventListener('submit', async (e) => {
              e.preventDefault();
              const fd = new FormData(e.target);
              const body = {
                serviceAreaId: fd.get('serviceAreaId') || undefined,
                commissionBps: fd.get('commissionPct') ? Math.round(Number(fd.get('commissionPct')) * 100) : null,
                commissionFreeUntil: fd.get('commissionFreeUntil') || null,
                reviewNote: fd.get('reviewNote') || null,
              };
              try {
                const res = await api(`/admin/partner-applications/${app.id}/approve`, { method: 'POST', body });
                closeModal();
                showTempPasswordModal('Store partner approved', app.email, res.temporaryPassword, {
                  storeName: app.storeName,
                  emailStatus: res.emailStatus,
                });
                await renderPartners();
              } catch (err) {
                flash(err.message, 'error');
              }
            });
          },
        );
      });
    });

    content.querySelectorAll('[data-reject]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const app = items.find((x) => x.id === btn.dataset.reject);
        openModal(
          `Reject ${app.storeName}`,
          `<form id="reject-form">
            <div class="field"><label>Reason *</label><textarea name="reviewNote" required minlength="3" rows="3"></textarea></div>
            <button type="submit" class="btn-danger">Reject application</button>
          </form>`,
          (el) => {
            el.querySelector('#reject-form').addEventListener('submit', async (e) => {
              e.preventDefault();
              const reviewNote = new FormData(e.target).get('reviewNote');
              try {
                await api(`/admin/partner-applications/${app.id}/reject`, { method: 'POST', body: { reviewNote } });
                closeModal();
                flash('Application rejected');
                await renderPartners();
              } catch (err) {
                flash(err.message, 'error');
              }
            });
          },
        );
      });
    });
  }

  // -------------------------------------------------------------------------
  // Stores
  // -------------------------------------------------------------------------
  async function renderStores() {
    const data = await api('/admin/stores');
    const items = data.items || [];
    content.innerHTML = `
      <div class="card">
        <div class="toolbar">
          <h2>Stores (${items.length})</h2>
          <button id="add-store-btn">+ Add store</button>
        </div>
        <div class="table-wrap"><table>
          <thead><tr><th>Store</th><th>Owner</th><th>Commission</th><th>Min order</th><th>Status</th><th>Actions</th></tr></thead>
          <tbody>
            ${items
              .map(
                (s) => `<tr>
                  <td><strong>${esc(s.name)}</strong><div class="muted">${esc(s.addressLine || '')} · Brgy. ${esc(s.barangay)}</div></td>
                  <td>${esc(s.owner.fullName)}<div class="muted">${esc(s.owner.email)}</div></td>
                  <td>${pct(s.effectiveCommissionBps)}${s.commissionBps === null ? ' <span class="muted">(default)</span>' : ''}${s.commissionFreeUntil ? `<div class="muted">Free until ${esc(s.commissionFreeUntil)}</div>` : ''}</td>
                  <td class="money">${peso(s.effectiveMinOrderCentavos)}</td>
                  <td>
                    <span class="pill ${s.isParticipating ? 'pill-green' : 'pill-red'}">${s.isParticipating ? 'Active' : 'Suspended'}</span>
                    ${s.isOpen ? '<span class="pill pill-amber">Open</span>' : '<span class="pill pill-gray">Closed</span>'}
                    ${s.suspendedReason ? `<div class="muted">${esc(s.suspendedReason)}</div>` : ''}
                  </td>
                  <td class="actions">
                    <button class="btn-sm btn-secondary" data-edit-store="${s.id}">Edit</button>
                    <button class="btn-sm btn-secondary" data-toggle-store="${s.id}">${s.isParticipating ? 'Suspend' : 'Activate'}</button>
                    <button class="btn-sm btn-danger" data-remove-store="${s.id}">Remove</button>
                  </td>
                </tr>`,
              )
              .join('')}
          </tbody>
        </table></div>
      </div>`;

    document.getElementById('add-store-btn').addEventListener('click', () => {
      openModal(
        'Add partner store',
        `<form id="create-store-form">
          <div class="grid-2">
            <div class="field"><label>Store name *</label><input name="storeName" required /></div>
            <div class="field"><label>Barangay *</label><select name="serviceAreaId" required>${cachedAreas.map((a) => `<option value="${a.id}">Brgy. ${esc(a.barangay)}</option>`).join('')}</select></div>
          </div>
          <div class="field"><label>Store address *</label><input name="addressLine" required /></div>
          <div class="grid-2">
            <div class="field"><label>Owner name *</label><input name="ownerName" required /></div>
            <div class="field"><label>Owner email *</label><input name="email" type="email" required /></div>
          </div>
          <div class="grid-3">
            <div class="field"><label>Phone</label><input name="phone" placeholder="09171234567" /></div>
            <div class="field"><label>Commission % (blank=default)</label><input name="commissionPct" type="number" step="0.5" min="0" max="50" /></div>
            <div class="field"><label>Min order ₱ (blank=default)</label><input name="minOrderPeso" type="number" step="1" min="0" /></div>
          </div>
          <div class="field"><label>Commission-free promo until (optional)</label><input name="commissionFreeUntil" type="date" /></div>
          <button type="submit">Create store</button>
        </form>`,
        (el) => {
          el.querySelector('#create-store-form').addEventListener('submit', async (e) => {
            e.preventDefault();
            const fd = new FormData(e.target);
            const body = {
              storeName: fd.get('storeName'),
              ownerName: fd.get('ownerName'),
              email: fd.get('email'),
              phone: fd.get('phone') || null,
              serviceAreaId: fd.get('serviceAreaId'),
              addressLine: fd.get('addressLine'),
              commissionBps: fd.get('commissionPct') ? Math.round(Number(fd.get('commissionPct')) * 100) : null,
              minOrderCentavos: fd.get('minOrderPeso') ? toCentavos(fd.get('minOrderPeso')) : null,
              commissionFreeUntil: fd.get('commissionFreeUntil') || null,
            };
            try {
              const res = await api('/admin/stores', { method: 'POST', body });
              closeModal();
              showTempPasswordModal('Store created', body.email, res.temporaryPassword, {
                storeName: body.storeName,
                emailStatus: res.emailStatus,
              });
              await renderStores();
            } catch (err) {
              flash(err.message, 'error');
            }
          });
        },
      );
    });

    content.querySelectorAll('[data-edit-store]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const s = items.find((x) => x.id === btn.dataset.editStore);
        openModal(
          `Edit ${s.name}`,
          `<form id="edit-store-form">
            <div class="field"><label>Store name</label><input name="name" value="${esc(s.name)}" required /></div>
            <div class="field"><label>Address</label><input name="addressLine" value="${esc(s.addressLine || '')}" required /></div>
            <div class="grid-2">
              <div class="field"><label>Commission % (blank=default)</label><input name="commissionPct" type="number" step="0.5" min="0" max="50" value="${s.commissionBps !== null ? s.commissionBps / 100 : ''}" /></div>
              <div class="field"><label>Min order ₱ (blank=default)</label><input name="minOrderPeso" type="number" step="1" min="0" value="${s.minOrderCentavos !== null ? s.minOrderCentavos / 100 : ''}" /></div>
            </div>
            <div class="field"><label>Commission-free until</label><input name="commissionFreeUntil" type="date" value="${esc(s.commissionFreeUntil || '')}" /></div>
            <button type="submit">Save changes</button>
          </form>`,
          (el) => {
            el.querySelector('#edit-store-form').addEventListener('submit', async (e) => {
              e.preventDefault();
              const fd = new FormData(e.target);
              const body = {
                name: fd.get('name'),
                addressLine: fd.get('addressLine'),
                commissionBps: fd.get('commissionPct') !== '' ? Math.round(Number(fd.get('commissionPct')) * 100) : null,
                minOrderCentavos: fd.get('minOrderPeso') !== '' ? toCentavos(fd.get('minOrderPeso')) : null,
                commissionFreeUntil: fd.get('commissionFreeUntil') || null,
              };
              try {
                await api(`/admin/stores/${s.id}`, { method: 'PATCH', body });
                closeModal();
                flash('Store updated');
                await renderStores();
              } catch (err) {
                flash(err.message, 'error');
              }
            });
          },
        );
      });
    });

    content.querySelectorAll('[data-toggle-store]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        const s = items.find((x) => x.id === btn.dataset.toggleStore);
        const next = !s.isParticipating;
        const reason = next ? null : prompt(`Reason for suspending ${s.name}?`, 'Suspended by admin');
        if (!next && reason === null) return;
        try {
          await api(`/admin/stores/${s.id}`, { method: 'PATCH', body: { isParticipating: next, suspendedReason: reason } });
          flash(next ? 'Store activated' : 'Store suspended');
          await renderStores();
        } catch (err) {
          flash(err.message, 'error');
        }
      });
    });

    content.querySelectorAll('[data-remove-store]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        const s = items.find((x) => x.id === btn.dataset.removeStore);
        if (!confirm(`Remove "${s.name}" from Kuhadala?\n\n• If it has no past orders, it will be permanently deleted.\n• If it has order history, it will be archived and its owner account disabled.`)) {
          return;
        }
        try {
          const res = await api(`/admin/stores/${s.id}`, { method: 'DELETE' });
          flash(
            res.deleted
              ? `"${s.name}" was permanently deleted.`
              : `"${s.name}" has order history, so it was removed from customers and its owner account disabled.`,
          );
          await renderStores();
        } catch (err) {
          flash(err.message, 'error');
        }
      });
    });
  }

  // -------------------------------------------------------------------------
  // Users & staff
  // -------------------------------------------------------------------------
  let userRoleFilter = '';
  async function renderUsers() {
    const data = await api('/admin/users' + (userRoleFilter ? `?role=${userRoleFilter}` : ''));
    const items = data.items || [];
    content.innerHTML = `
      <div class="card">
        <div class="toolbar">
          <div style="display:flex;gap:8px;align-items:center;">
            <h2 style="margin:0;">Users &amp; staff</h2>
            <select id="role-filter" style="width:auto;">
              <option value="">All roles</option>
              ${['RIDER', 'DISPATCHER', 'STORE', 'CUSTOMER', 'ADMIN'].map((r) => `<option value="${r}" ${r === userRoleFilter ? 'selected' : ''}>${r}</option>`).join('')}
            </select>
          </div>
          <button id="add-staff-btn">+ Add rider / dispatcher / admin</button>
        </div>
        <div class="table-wrap"><table>
          <thead><tr><th>Name</th><th>Role</th><th>Details</th><th>Status</th><th>Actions</th></tr></thead>
          <tbody>
            ${items
              .map(
                (u) => `<tr>
                  <td><strong>${esc(u.fullName)}</strong><div class="muted">${esc(u.email)} ${u.phone ? '· ' + esc(u.phone) : ''}</div></td>
                  <td><span class="pill pill-gray">${esc(u.role)}</span></td>
                  <td class="muted">
                    ${u.rider ? `${esc(u.rider.vehicleType)} ${esc(u.rider.plateNumber || '')} (${esc(u.rider.availability)})` : ''}
                    ${u.storeName ? `Store: ${esc(u.storeName)}` : ''}
                    ${u.customerStats ? `Delivered: ${u.customerStats.deliveredOrders} · Failed strikes: ${u.customerStats.failedStrikes}` : ''}
                  </td>
                  <td><span class="pill ${u.isActive ? 'pill-green' : 'pill-red'}">${u.isActive ? 'Active' : 'Disabled'}</span></td>
                  <td class="actions">
                    <button class="btn-sm btn-secondary" data-reset-pw="${u.id}">Reset password</button>
                    <button class="btn-sm ${u.isActive ? 'btn-danger' : ''}" data-toggle-user="${u.id}">${u.isActive ? 'Disable' : 'Enable'}</button>
                    ${u.customerStats && u.customerStats.failedStrikes > 0 ? `<button class="btn-sm" data-clear-strikes="${u.id}">Clear strikes</button>` : ''}
                  </td>
                </tr>`,
              )
              .join('')}
          </tbody>
        </table></div>
      </div>`;

    document.getElementById('role-filter').addEventListener('change', (e) => {
      userRoleFilter = e.target.value;
      renderUsers();
    });

    document.getElementById('add-staff-btn').addEventListener('click', () => {
      openModal(
        'Add staff account',
        `<form id="add-staff-form">
          <div class="field">
            <label>Role *</label>
            <select name="role" id="new-role">
              <option value="RIDER">Rider (Driver)</option>
              <option value="DISPATCHER">Dispatcher</option>
              <option value="ADMIN">Admin</option>
            </select>
          </div>
          <div class="grid-2">
            <div class="field"><label>Full name *</label><input name="fullName" required /></div>
            <div class="field"><label>Phone</label><input name="phone" placeholder="09181234567" /></div>
          </div>
          <div class="field"><label>Email *</label><input name="email" type="email" required /></div>
          <div id="rider-fields" class="grid-2">
            <div class="field"><label>Vehicle type *</label><input name="vehicleType" value="Motorcycle" /></div>
            <div class="field"><label>Plate number</label><input name="plateNumber" placeholder="123-ABC" /></div>
          </div>
          <button type="submit">Create account</button>
        </form>`,
        (el) => {
          const roleSel = el.querySelector('#new-role');
          const riderFields = el.querySelector('#rider-fields');
          roleSel.addEventListener('change', () => riderFields.classList.toggle('hidden', roleSel.value !== 'RIDER'));
          el.querySelector('#add-staff-form').addEventListener('submit', async (e) => {
            e.preventDefault();
            const fd = new FormData(e.target);
            const role = fd.get('role');
            const body = {
              role,
              fullName: fd.get('fullName'),
              email: fd.get('email'),
              phone: fd.get('phone') || null,
              ...(role === 'RIDER' ? { vehicleType: fd.get('vehicleType'), plateNumber: fd.get('plateNumber') || null } : {}),
            };
            try {
              const res = await api('/admin/users', { method: 'POST', body });
              closeModal();
              showTempPasswordModal(`${role} created`, body.email, res.temporaryPassword);
              await renderUsers();
            } catch (err) {
              flash(err.message, 'error');
            }
          });
        },
      );
    });

    content.querySelectorAll('[data-reset-pw]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        const u = items.find((x) => x.id === btn.dataset.resetPw);
        if (!confirm(`Generate a new temporary password for ${u.email}?`)) return;
        try {
          const res = await api(`/admin/users/${u.id}`, { method: 'PATCH', body: { resetPassword: true } });
          showTempPasswordModal('Password reset', u.email, res.temporaryPassword, { emailStatus: res.emailStatus });
        } catch (err) {
          flash(err.message, 'error');
        }
      });
    });

    content.querySelectorAll('[data-toggle-user]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        const u = items.find((x) => x.id === btn.dataset.toggleUser);
        try {
          await api(`/admin/users/${u.id}`, { method: 'PATCH', body: { isActive: !u.isActive } });
          flash(u.isActive ? 'Account disabled' : 'Account enabled');
          await renderUsers();
        } catch (err) {
          flash(err.message, 'error');
        }
      });
    });

    content.querySelectorAll('[data-clear-strikes]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        const u = items.find((x) => x.id === btn.dataset.clearStrikes);
        try {
          await api(`/admin/users/${u.id}`, { method: 'PATCH', body: { clearStrikes: true } });
          flash(`Cleared COD strikes for ${u.fullName}`);
          await renderUsers();
        } catch (err) {
          flash(err.message, 'error');
        }
      });
    });
  }

  // -------------------------------------------------------------------------
  // Service areas
  // -------------------------------------------------------------------------
  async function renderAreas() {
    const [data, settings] = await Promise.all([api('/admin/service-areas'), api('/admin/settings')]);
    cachedAreas = data.items || [];
    const baseFee = settings.baseDeliveryFeeCentavos ?? 3500;
    const baseKm = settings.baseDeliveryDistanceKm ?? 3;
    const extraKmFee = settings.extraKmFeeCentavos ?? 1000;
    const maxKm = settings.maxDeliveryDistanceKm ?? 10;
    const pabiliBase = settings.pabiliServiceFeeCentavos ?? 4500;
    const calcExtra = (km) => Math.max(0, Math.ceil(Number(km || 0) - baseKm)) * extraKmFee;
    const calcDelivery = (km) => baseFee + calcExtra(km);
    const calcPabili = (km) => pabiliBase + calcExtra(km);

    content.innerHTML = `
      <div class="card">
        <div class="toolbar">
          <div>
            <h2>Service areas (Barangays)</h2>
            <p class="muted" style="margin:4px 0 0;">Rate formula: ${peso(baseFee)} for first ${baseKm} km + ${peso(extraKmFee)}/km (max ${maxKm} km)</p>
          </div>
          <button id="add-area-btn">+ Add barangay</button>
        </div>
        <div class="table-wrap"><table>
          <thead><tr><th>Barangay</th><th>Distance</th><th>Delivery fee</th><th>Pabili fee</th><th>Status</th><th>Actions</th></tr></thead>
          <tbody>
            ${cachedAreas
              .map(
                (a) => `<tr>
                  <td><strong>Brgy. ${esc(a.barangay)}</strong><div class="muted">${esc(a.municipality)}, ${esc(a.province)}</div></td>
                  <td>${Number(a.distanceKm ?? 2).toFixed(1)} km${Number(a.distanceKm ?? 2) > maxKm ? ' <span class="pill pill-red">Over cap</span>' : ''}</td>
                  <td class="money">${peso(a.deliveryFeeCentavos)}</td>
                  <td class="money">${peso(calcPabili(a.distanceKm ?? 2))}</td>
                  <td><span class="pill ${a.isActive ? 'pill-green' : 'pill-gray'}">${a.isActive ? 'Active' : 'Inactive'}</span></td>
                  <td class="actions">
                    <button class="btn-sm btn-secondary" data-edit-area="${a.id}">Edit</button>
                    <button class="btn-sm ${a.isActive ? 'btn-danger' : ''}" data-toggle-area="${a.id}">${a.isActive ? 'Disable' : 'Enable'}</button>
                  </td>
                </tr>`,
              )
              .join('')}
          </tbody>
        </table></div>
      </div>`;

    document.getElementById('add-area-btn').addEventListener('click', () => {
      openModal(
        'Add barangay',
        `<form id="add-area-form">
          <div class="field"><label>Barangay name *</label><input name="barangay" required placeholder="e.g. Banlag" /></div>
          <div class="field"><label>Distance from Poblacion (km) *</label><input name="distanceKm" type="number" step="0.5" min="0" max="100" value="2" required /></div>
          <div class="field"><label>Delivery fee (₱) *</label><input name="feePeso" type="number" step="1" min="0" value="${baseFee / 100}" required /></div>
          <p class="muted" id="area-fee-hint">Auto-calculated: ${peso(baseFee)} base (first ${baseKm} km) + ${peso(extraKmFee)}/km</p>
          <button type="submit">Add service area</button>
        </form>`,
        (el) => {
          const kmInput = el.querySelector('input[name="distanceKm"]');
          const feeInput = el.querySelector('input[name="feePeso"]');
          kmInput.addEventListener('input', () => {
            feeInput.value = String(calcDelivery(kmInput.value) / 100);
          });
          el.querySelector('#add-area-form').addEventListener('submit', async (e) => {
            e.preventDefault();
            const fd = new FormData(e.target);
            try {
              await api('/admin/service-areas', {
                method: 'POST',
                body: {
                  barangay: fd.get('barangay'),
                  distanceKm: Number(fd.get('distanceKm')),
                  deliveryFeeCentavos: toCentavos(fd.get('feePeso')),
                },
              });
              closeModal();
              flash('Service area added');
              await renderAreas();
            } catch (err) {
              flash(err.message, 'error');
            }
          });
        },
      );
    });

    content.querySelectorAll('[data-edit-area]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const a = cachedAreas.find((x) => x.id === btn.dataset.editArea);
        openModal(
          `Edit Brgy. ${a.barangay}`,
          `<form id="edit-area-form">
            <div class="field"><label>Distance from Poblacion (km) *</label><input name="distanceKm" type="number" step="0.5" min="0" max="100" value="${Number(a.distanceKm ?? 2)}" required /></div>
            <div class="field"><label>Delivery fee (₱) *</label><input name="feePeso" type="number" step="1" min="0" value="${a.deliveryFeeCentavos / 100}" required /></div>
            <p class="muted">Changing distance auto-updates the delivery fee using ${peso(baseFee)} (first ${baseKm} km) + ${peso(extraKmFee)}/km.</p>
            <button type="submit">Save changes</button>
          </form>`,
          (el) => {
            const kmInput = el.querySelector('input[name="distanceKm"]');
            const feeInput = el.querySelector('input[name="feePeso"]');
            kmInput.addEventListener('input', () => {
              feeInput.value = String(calcDelivery(kmInput.value) / 100);
            });
            el.querySelector('#edit-area-form').addEventListener('submit', async (e) => {
              e.preventDefault();
              const fd = new FormData(e.target);
              const c = toCentavos(fd.get('feePeso'));
              if (c === null) return flash('Enter a valid peso amount', 'error');
              try {
                await api(`/admin/service-areas/${a.id}`, {
                  method: 'PATCH',
                  body: { distanceKm: Number(fd.get('distanceKm')), deliveryFeeCentavos: c },
                });
                closeModal();
                flash('Service area updated');
                await renderAreas();
              } catch (err) {
                flash(err.message, 'error');
              }
            });
          },
        );
      });
    });

    content.querySelectorAll('[data-toggle-area]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        const a = cachedAreas.find((x) => x.id === btn.dataset.toggleArea);
        try {
          await api(`/admin/service-areas/${a.id}`, { method: 'PATCH', body: { isActive: !a.isActive } });
          flash('Service area updated');
          await renderAreas();
        } catch (err) {
          flash(err.message, 'error');
        }
      });
    });
  }

  // -------------------------------------------------------------------------
  // Orders
  // -------------------------------------------------------------------------
  async function renderOrders() {
    const data = await api('/admin/orders?scope=all&limit=50');
    const items = data.items || [];
    const cancellable = new Set(['PENDING_STORE_CONFIRMATION', 'PREPARING', 'READY_FOR_PICKUP', 'RIDER_ASSIGNED']);
    content.innerHTML = `
      <div class="card">
        <h2>Recent orders (${items.length})</h2>
        <div class="table-wrap"><table>
          <thead><tr><th>Order</th><th>Store / Customer</th><th>Total</th><th>Status</th><th>Rider</th><th>Actions</th></tr></thead>
          <tbody>
            ${items
              .map(
                (o) => `<tr>
                  <td><strong>${esc(o.orderNumber)}</strong><div class="muted">${fmtDate(o.createdAt)}</div></td>
                  <td>${esc(o.storeName)}<div class="muted">${esc(o.customerName)} · Brgy. ${esc(o.barangay)}</div></td>
                  <td class="money">${peso(o.totalCentavos)}<div class="muted">${esc(o.paymentMethod || 'COD')} · ${esc(o.paymentStatus)}${o.paymentReferenceNumber ? ' · Ref ' + esc(o.paymentReferenceNumber) : ''}</div></td>
                  <td><span class="pill ${o.status === 'DELIVERED' ? 'pill-green' : o.status === 'FAILED_DELIVERY' || o.status === 'DECLINED_BY_STORE' || o.status === 'CANCELLED' ? 'pill-red' : 'pill-amber'}">${esc(o.statusLabel)}</span></td>
                  <td>${esc(o.riderName || '—')}</td>
                  <td class="actions">
                    <button class="btn-sm btn-secondary" data-view-order="${o.id}">Details</button>
                    ${o.paymentMethod === 'GCASH' && o.paymentStatus === 'PENDING' ? `<button class="btn-sm" data-verify-gcash="${o.id}">Verify GCash</button>` : ''}
                    ${cancellable.has(o.status) ? `<button class="btn-sm btn-danger" data-cancel-order="${o.id}">Cancel</button>` : ''}
                  </td>
                </tr>`,
              )
              .join('')}
          </tbody>
        </table></div>
      </div>`;

    content.querySelectorAll('[data-view-order]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        try {
          const o = await api(`/admin/orders/${btn.dataset.viewOrder}`);
          const s = o.settlement || {};
          const badges = [
            o.sukiFreeDelivery ? '<span class="pill pill-green">Suki FREE delivery</span>' : '',
            o.quickStopFeeCentavos > 0 ? `<span class="pill pill-amber">Hapit +${peso(o.quickStopFeeCentavos)}</span>` : '',
            o.isGift ? '<span class="pill pill-amber">Padala sa Balay (Gift)</span>' : '',
          ].filter(Boolean).join(' ');
          const starsHtml = o.review
            ? `<div style="margin:10px 0;padding:10px 12px;border:1px solid var(--border);border-radius:12px;">
                 <strong>Customer rating:</strong> ${'★'.repeat(o.review.rating)}${'☆'.repeat(5 - o.review.rating)} (${o.review.rating}/5)
                 ${o.review.comment ? `<div class="muted" style="margin-top:4px;">"${esc(o.review.comment)}"</div>` : ''}
               </div>`
            : '';
          const proofHtml = o.deliveryProofImageUrl
            ? `<div style="margin:10px 0;">
                 <strong>Delivery proof photo:</strong><br/>
                 <a href="${esc(o.deliveryProofImageUrl)}" target="_blank" rel="noopener">
                   <img src="${esc(o.deliveryProofImageUrl)}" alt="Delivery proof" style="margin-top:6px;max-width:100%;max-height:220px;border-radius:12px;border:1px solid var(--border);object-fit:cover;" />
                 </a>
               </div>`
            : '';
          openModal(
            `${o.orderNumber} — ${o.statusLabel}`,
            `${badges ? `<div style="margin-bottom:10px;display:flex;gap:6px;flex-wrap:wrap;">${badges}</div>` : ''}
             <p><strong>Store:</strong> ${esc(o.store.name)}<br/>
             <strong>Customer:</strong> ${esc(o.customer.fullName)} (${esc(o.delivery.contactPhone)})<br/>
             <strong>Address:</strong> ${esc(o.delivery.addressLine)}, Brgy. ${esc(o.delivery.serviceArea.barangay)}${o.delivery.latitude != null && o.delivery.longitude != null ? ` · <a href="https://www.google.com/maps?q=${o.delivery.latitude},${o.delivery.longitude}" target="_blank" rel="noopener">📍 Open Pin</a>` : ''}</p>
             ${o.quickStopNote ? `<div class="alert alert-warn"><strong>Hapit / Quick Stop (+${peso(o.quickStopFeeCentavos)}):</strong> ${esc(o.quickStopNote)}</div>` : ''}
             ${o.isGift ? `<div class="alert alert-success"><strong>Padala sa Balay (Gift)</strong>${o.giftSenderName ? ` from ${esc(o.giftSenderName)}` : ''}${o.giftMessage ? `: "${esc(o.giftMessage)}"` : ''}</div>` : ''}
             <hr style="border:none;border-top:1px solid var(--border);margin:12px 0;" />
             <p class="money">Subtotal: ${peso(o.subtotalCentavos)} · Delivery fee: ${o.sukiFreeDelivery ? 'FREE (Suki)' : peso(o.deliveryFeeCentavos)}${o.quickStopFeeCentavos > 0 ? ` · Hapit: ${peso(o.quickStopFeeCentavos)}` : ''} · Total: ${peso(o.totalCentavos)}</p>
             <p class="muted">Store payout: ${peso(s.storePayoutCentavos)} · Commission (${pct(s.commissionBps)}): ${peso(s.commissionCentavos)}<br/>
             Rider earning: ${peso(s.riderEarningCentavos)} · Platform delivery cut: ${peso(s.platformFeeCentavos)}</p>
             ${starsHtml}
             ${proofHtml}
             ${o.failureReason ? `<div class="alert alert-error">Failed: ${esc(o.failureReason)} (calls: ${o.callAttempts ?? 0})</div>` : ''}
             ${o.cancelReason ? `<div class="alert alert-warn">Cancelled: ${esc(o.cancelReason)}</div>` : ''}`,
          );
        } catch (err) {
          flash(err.message, 'error');
        }
      });
    });

    content.querySelectorAll('[data-verify-gcash]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        if (!confirm('Confirm that you received this GCash payment?')) return;
        try {
          await api(`/admin/orders/${btn.dataset.verifyGcash}/verify-gcash`, { method: 'POST', body: {} });
          flash('GCash payment verified');
          await renderOrders();
        } catch (err) {
          flash(err.message, 'error');
        }
      });
    });

    content.querySelectorAll('[data-cancel-order]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        const reason = prompt('Reason for cancelling this order?');
        if (!reason || reason.trim().length < 3) return;
        try {
          await api(`/admin/orders/${btn.dataset.cancelOrder}/cancel`, { method: 'POST', body: { reason: reason.trim() } });
          flash('Order cancelled');
          await renderOrders();
        } catch (err) {
          flash(err.message, 'error');
        }
      });
    });
  }

  // -------------------------------------------------------------------------
  // Pabili (Buy-for-Me requests from unpartnered stores)
  // -------------------------------------------------------------------------
  async function renderPabili() {
    const [data, users] = await Promise.all([api('/pabili?scope=all&limit=50'), api('/admin/users?role=RIDER')]);
    const items = data.items || [];
    const riders = (users.items || []).filter((u) => u.isActive && u.rider?.availability === 'AVAILABLE');
    content.innerHTML = `
      <div class="card">
        <h2>Pabili / Buy-for-Me requests (${items.length})</h2>
        <p class="muted">Custom orders from any store in Monkayo — even stores that haven't partnered yet.</p>
        ${
          items.length === 0
            ? '<p class="muted">No Pabili requests yet.</p>'
            : `<div class="table-wrap"><table>
                <thead><tr><th>Request</th><th>Store &amp; items</th><th>Customer</th><th>Budget / Total</th><th>Status / Rider</th><th>Actions</th></tr></thead>
                <tbody>
                  ${items
                    .map(
                      (p) => `<tr>
                        <td><strong>${esc(p.requestNumber)}</strong>
                          ${p.category && p.category !== 'OTHER' ? `<div style="margin-top:4px;"><span class="pill ${p.category === 'PHARMACY' ? 'pill-green' : 'pill-gray'}">${esc(p.categoryLabel || p.category)}</span></div>` : ''}
                          <div class="muted">${fmtDate(p.createdAt)}</div>
                        </td>
                        <td><strong>${esc(p.storeName)}</strong>${p.storeLocation ? `<div class="muted">${esc(p.storeLocation)}</div>` : ''}<div style="margin-top:4px;white-space:pre-wrap;">${esc(p.itemsText)}</div>
                          <div class="muted" style="margin-top:4px;">If out of stock: ${esc(p.substitutionPolicyLabel || p.substitutionPolicy || 'Call me first')}</div>
                          ${p.attachmentImageUrl ? `<div style="margin-top:4px;"><a href="${esc(p.attachmentImageUrl)}" target="_blank" rel="noopener">View prescription / item photo</a></div>` : ''}
                        </td>
                        <td>${esc(p.customer.fullName)}<div class="muted">${esc(p.delivery.addressLine)}, Brgy. ${esc(p.delivery.barangay)} · ${esc(p.delivery.contactPhone)}</div>${p.delivery.latitude != null && p.delivery.longitude != null ? `<div style="margin-top:4px;"><a href="https://www.google.com/maps?q=${p.delivery.latitude},${p.delivery.longitude}" target="_blank" rel="noopener">📍 Open Pin in Maps</a></div>` : ''}</td>
                        <td class="money">${p.actualItemsCentavos != null ? `Receipt ${peso(p.actualItemsCentavos)}` : `Est. ${peso(p.estimatedBudgetCentavos)}`}<div class="muted">Fee ${peso(p.serviceFeeCentavos)}</div></td>
                        <td><span class="pill ${p.status === 'DELIVERED' ? 'pill-green' : p.status === 'CANCELLED' || p.status === 'FAILED_DELIVERY' ? 'pill-red' : 'pill-amber'}">${esc(p.statusLabel)}</span>
                            <div class="muted">${esc(p.rider?.fullName || 'Unassigned')}</div></td>
                        <td class="actions">
                          ${p.status === 'PENDING_DISPATCH' || p.status === 'RIDER_ASSIGNED' ? `<button class="btn-sm" data-assign-pabili="${p.id}">Assign rider</button>` : ''}
                          ${p.status !== 'DELIVERED' && p.status !== 'CANCELLED' && p.status !== 'FAILED_DELIVERY' ? `<button class="btn-sm btn-danger" data-cancel-pabili="${p.id}">Cancel</button>` : ''}
                        </td>
                      </tr>`,
                    )
                    .join('')}
                </tbody>
              </table></div>`
        }
      </div>`;

    content.querySelectorAll('[data-assign-pabili]').forEach((btn) => {
      btn.addEventListener('click', () => {
        if (!riders.length) return flash('No on-duty riders available right now', 'error');
        openModal(
          'Assign rider to Pabili',
          `<form id="assign-pabili-form">
            <div class="field"><label>Available riders</label><select name="riderId">${riders.map((r) => `<option value="${r.id}">${esc(r.fullName)} (${esc(r.rider.vehicleType)})</option>`).join('')}</select></div>
            <button type="submit">Assign rider</button>
          </form>`,
          (el) => {
            el.querySelector('#assign-pabili-form').addEventListener('submit', async (e) => {
              e.preventDefault();
              const riderId = new FormData(e.target).get('riderId');
              try {
                await api(`/pabili/${btn.dataset.assignPabili}/assign`, { method: 'POST', body: { riderId } });
                closeModal();
                flash('Rider assigned to Pabili request');
                await renderPabili();
              } catch (err) {
                flash(err.message, 'error');
              }
            });
          },
        );
      });
    });

    content.querySelectorAll('[data-cancel-pabili]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        const reason = prompt('Reason for cancelling this Pabili request?');
        if (!reason) return;
        try {
          await api(`/pabili/${btn.dataset.cancelPabili}/cancel`, { method: 'POST', body: { reason } });
          flash('Pabili request cancelled');
          await renderPabili();
        } catch (err) {
          flash(err.message, 'error');
        }
      });
    });
  }

  // -------------------------------------------------------------------------
  // Rider cash remittances
  // -------------------------------------------------------------------------
  async function renderCash() {
    const data = await api('/admin/riders/cash');
    const items = data.items || [];
    content.innerHTML = `
      <div class="card">
        <h2>Rider cash ledger</h2>
        <p class="muted">Positive balance = rider owes Kuhadala (commission + platform fee from collected COD orders). Negative = Kuhadala owes rider (e.g. failed delivery compensation).</p>
        <div class="table-wrap"><table>
          <thead><tr><th>Rider</th><th>Collected orders</th><th>Owed from orders</th><th>Failed comp.</th><th>Remitted</th><th>Balance</th><th>Action</th></tr></thead>
          <tbody>
            ${items
              .map(
                (r) => `<tr>
                  <td><strong>${esc(r.fullName)}</strong><div class="muted">${esc(r.phone || '')}</div></td>
                  <td>${r.collectedOrderCount}</td>
                  <td class="money">${peso(r.owedFromOrdersCentavos)}</td>
                  <td class="money">${peso(r.compensationCentavos)}</td>
                  <td class="money">${peso(r.remittedCentavos)}</td>
                  <td class="money"><span class="pill ${r.balanceCentavos > 0 ? 'pill-amber' : r.balanceCentavos < 0 ? 'pill-red' : 'pill-green'}">${peso(r.balanceCentavos)}</span></td>
                  <td><button class="btn-sm" data-cash-rider="${r.riderId}">Record cash</button></td>
                </tr>`,
              )
              .join('')}
          </tbody>
        </table></div>
      </div>`;

    content.querySelectorAll('[data-cash-rider]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const r = items.find((x) => x.riderId === btn.dataset.cashRider);
        openModal(
          `Record cash — ${r.fullName}`,
          `<p class="muted">Current balance: <strong>${peso(r.balanceCentavos)}</strong></p>
          <form id="cash-form">
            <div class="field">
              <label>Type</label>
              <select name="kind">
                <option value="REMITTANCE" ${r.balanceCentavos >= 0 ? 'selected' : ''}>Remittance (rider pays Kuhadala)</option>
                <option value="PAYOUT" ${r.balanceCentavos < 0 ? 'selected' : ''}>Payout (Kuhadala pays rider)</option>
              </select>
            </div>
            <div class="field"><label>Amount (₱) *</label><input name="amountPeso" type="number" step="0.01" min="0.01" value="${Math.abs(r.balanceCentavos / 100).toFixed(2)}" required /></div>
            <div class="field"><label>Note (e.g. GCash ref / Cash)</label><input name="note" placeholder="End-of-day cash remittance" /></div>
            <button type="submit">Save</button>
          </form>`,
          (el) => {
            el.querySelector('#cash-form').addEventListener('submit', async (e) => {
              e.preventDefault();
              const fd = new FormData(e.target);
              const amountCentavos = toCentavos(fd.get('amountPeso'));
              if (!amountCentavos) return flash('Enter a valid amount', 'error');
              try {
                await api(`/admin/riders/${r.riderId}/cash`, {
                  method: 'POST',
                  body: { kind: fd.get('kind'), amountCentavos, note: fd.get('note') || null },
                });
                closeModal();
                flash('Cash movement recorded');
                await renderCash();
              } catch (err) {
                flash(err.message, 'error');
              }
            });
          },
        );
      });
    });
  }

  // -------------------------------------------------------------------------
  // Reports & platform settings
  // -------------------------------------------------------------------------
  async function renderReportsAndSettings() {
    const today = new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Manila' });
    const [report, settings] = await Promise.all([api(`/admin/reports/summary?from=${today}&to=${today}`), api('/admin/settings')]);
    content.innerHTML = `
      <div class="card">
        <div class="toolbar">
          <h2>Financial report</h2>
          <form id="report-form" style="display:flex;gap:8px;align-items:center;">
            <input type="date" name="from" value="${report.period.from}" style="width:auto;" />
            <span>to</span>
            <input type="date" name="to" value="${report.period.to}" style="width:auto;" />
            <button type="submit" class="btn-sm">Run</button>
          </form>
        </div>
        <div id="report-body">${renderReportHtml(report)}</div>
      </div>

      <div class="card">
        <h2>Platform business settings</h2>
        <form id="settings-form">
          <div class="grid-3">
            <div class="field"><label>Default store commission (%)</label><input name="commissionPct" type="number" step="0.5" min="0" max="50" value="${settings.defaultCommissionBps / 100}" required /></div>
            <div class="field"><label>Default minimum order (₱)</label><input name="minOrderPeso" type="number" step="1" min="0" value="${settings.defaultMinOrderCentavos / 100}" required /></div>
            <div class="field"><label>Kuhadala cut of delivery fee (₱)</label><input name="deliveryCutPeso" type="number" step="1" min="0" value="${settings.platformDeliveryCutCentavos / 100}" required /></div>
            <div class="field"><label>New customer COD limit (₱, 0=off)</label><input name="newCustomerLimitPeso" type="number" step="1" min="0" value="${settings.newCustomerOrderLimitCentavos / 100}" required /></div>
            <div class="field"><label>Completed orders to unlock limit</label><input name="newCustomerThreshold" type="number" min="0" max="100" value="${settings.newCustomerDeliveredThreshold}" required /></div>
            <div class="field"><label>Max failed deliveries before COD block</label><input name="maxFailed" type="number" min="0" max="100" value="${settings.maxFailedDeliveries}" required /></div>
            <div class="field"><label>Support mobile number</label><input name="supportPhone" placeholder="09171234567" value="${esc(settings.supportPhone || '')}" /></div>
            <div class="field"><label>Support Facebook / Messenger URL</label><input name="supportFb" placeholder="https://m.me/kuhadala" value="${esc(settings.supportFacebookUrl || '')}" /></div>
            <div class="field"><label>Latest Android versionCode</label><input name="latestVersion" type="number" min="1" value="${settings.latestAndroidVersionCode || 1}" required /></div>
          </div>
          <div class="field"><label>Latest APK download URL (for in-app update banner)</label><input name="apkUrl" placeholder="https://..." value="${esc(settings.androidDownloadUrl || '')}" /></div>
          <div class="grid-2">
            <div class="field"><label>GCash account name (Direct mode)</label><input name="gcashName" placeholder="e.g. Kuhadala Delivery" value="${esc(settings.gcashAccountName || '')}" /></div>
            <div class="field"><label>GCash mobile number (Direct mode)</label><input name="gcashPhone" placeholder="09171234567" value="${esc(settings.gcashMobileNumber || '')}" /></div>
            <div class="field"><label>Pabili base fee (₱, first ${settings.baseDeliveryDistanceKm ?? 3} km)</label><input name="pabiliFeePeso" type="number" step="1" min="0" value="${(settings.pabiliServiceFeeCentavos || 4500) / 100}" required /></div>
            <div class="field"><label>Kuhadala cut of Pabili fee (₱)</label><input name="pabiliCutPeso" type="number" step="1" min="0" value="${(settings.pabiliPlatformCutCentavos || 1000) / 100}" required /></div>
            <div class="field"><label>Base delivery fee (₱)</label><input name="baseDeliveryFeePeso" type="number" step="1" min="0" value="${(settings.baseDeliveryFeeCentavos ?? 3500) / 100}" required /></div>
            <div class="field"><label>Base distance included (km)</label><input name="baseDeliveryDistanceKm" type="number" step="0.5" min="0" max="50" value="${settings.baseDeliveryDistanceKm ?? 3}" required /></div>
            <div class="field"><label>Extra per-km fee (₱/km, goes to rider)</label><input name="extraKmFeePeso" type="number" step="1" min="0" value="${(settings.extraKmFeeCentavos ?? 1000) / 100}" required /></div>
            <div class="field"><label>Max delivery distance cap (km)</label><input name="maxDeliveryDistanceKm" type="number" step="0.5" min="1" max="100" value="${settings.maxDeliveryDistanceKm ?? 10}" required /></div>
          </div>
          <div class="field">
            <label style="display:flex;align-items:center;gap:8px;font-weight:500;">
              <input type="checkbox" name="gcashEnabled" style="width:auto;" ${settings.gcashEnabled ? 'checked' : ''} />
              Enable GCash payments at checkout
            </label>
          </div>
          <div class="field">
            <label style="display:flex;align-items:center;gap:8px;font-weight:500;">
              <input type="checkbox" name="coverFailed" style="width:auto;" ${settings.platformCoversFailedDelivery ? 'checked' : ''} />
              Kuhadala still pays the rider's delivery earning when a COD delivery fails
            </label>
          </div>
          <button type="submit">Save platform settings</button>
        </form>
      </div>`;

    document.getElementById('report-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      const fd = new FormData(e.target);
      try {
        const rep = await api(`/admin/reports/summary?from=${fd.get('from')}&to=${fd.get('to')}`);
        document.getElementById('report-body').innerHTML = renderReportHtml(rep);
      } catch (err) {
        flash(err.message, 'error');
      }
    });

    document.getElementById('settings-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      const fd = new FormData(e.target);
      try {
        await api('/admin/settings', {
          method: 'PATCH',
          body: {
            defaultCommissionBps: Math.round(Number(fd.get('commissionPct')) * 100),
            defaultMinOrderCentavos: toCentavos(fd.get('minOrderPeso')),
            platformDeliveryCutCentavos: toCentavos(fd.get('deliveryCutPeso')),
            newCustomerOrderLimitCentavos: toCentavos(fd.get('newCustomerLimitPeso')),
            newCustomerDeliveredThreshold: Number(fd.get('newCustomerThreshold')),
            maxFailedDeliveries: Number(fd.get('maxFailed')),
            platformCoversFailedDelivery: fd.get('coverFailed') === 'on',
            supportPhone: fd.get('supportPhone') || null,
            supportFacebookUrl: fd.get('supportFb') || null,
            latestAndroidVersionCode: Number(fd.get('latestVersion') || 1),
            androidDownloadUrl: fd.get('apkUrl') || null,
            gcashEnabled: fd.get('gcashEnabled') === 'on',
            gcashAccountName: fd.get('gcashName') || null,
            gcashMobileNumber: fd.get('gcashPhone') || null,
            pabiliServiceFeeCentavos: toCentavos(fd.get('pabiliFeePeso')),
            pabiliPlatformCutCentavos: toCentavos(fd.get('pabiliCutPeso')),
            baseDeliveryFeeCentavos: toCentavos(fd.get('baseDeliveryFeePeso')),
            baseDeliveryDistanceKm: Number(fd.get('baseDeliveryDistanceKm')),
            extraKmFeeCentavos: toCentavos(fd.get('extraKmFeePeso')),
            maxDeliveryDistanceKm: Number(fd.get('maxDeliveryDistanceKm')),
          },
        });
        flash('Platform settings saved');
      } catch (err) {
        flash(err.message, 'error');
      }
    });
  }

  function renderReportHtml(rep) {
    const t = rep.totals;
    return `
      <div class="grid-4" style="margin-bottom:14px;">
        <div class="stat-card" style="background:var(--canvas);"><div class="stat-label">Delivered / Failed</div><div class="stat-value">${t.deliveredCount} / ${t.failedCount}</div></div>
        <div class="stat-card" style="background:var(--canvas);"><div class="stat-label">Total GMV</div><div class="stat-value">${peso(t.gmvCentavos)}</div></div>
        <div class="stat-card" style="background:var(--canvas);"><div class="stat-label">Kuhadala revenue</div><div class="stat-value">${peso(t.platformRevenueCentavos)}</div></div>
        <div class="stat-card" style="background:var(--canvas);"><div class="stat-label">Rider earnings</div><div class="stat-value">${peso(t.riderEarningsCentavos)}</div></div>
      </div>
      ${
        rep.byStore.length
          ? `<h3>By store</h3><div class="table-wrap"><table><thead><tr><th>Store</th><th>Orders</th><th>Subtotal</th><th>Commission</th><th>Store payout</th></tr></thead><tbody>
              ${rep.byStore.map((s) => `<tr><td>${esc(s.storeName)}</td><td>${s.deliveredCount}</td><td class="money">${peso(s.subtotalCentavos)}</td><td class="money">${peso(s.commissionCentavos)}</td><td class="money">${peso(s.storePayoutCentavos)}</td></tr>`).join('')}
            </tbody></table></div>`
          : '<p class="muted">No delivered orders in this period.</p>'
      }`;
  }

  // Boot
  (async function boot() {
    if (!tokens?.accessToken) {
      loginView.classList.remove('hidden');
      return;
    }
    try {
      const me = await api('/auth/me');
      if (me.user.role !== 'ADMIN') throw new Error('Not admin');
      await startApp(me.user);
    } catch {
      logout();
    }
  })();
})();

(() => {
  'use strict';

  function formatPeso(centavos) {
    if (typeof centavos !== 'number' || !Number.isFinite(centavos)) return '₱0.00';
    return '₱' + (centavos / 100).toFixed(2);
  }

  function formatMegabytes(bytes) {
    if (typeof bytes !== 'number' || !Number.isFinite(bytes) || bytes <= 0) return '';
    return (bytes / (1024 * 1024)).toFixed(1) + ' MB';
  }

  // Mobile navigation toggle
  const navToggle = document.getElementById('nav-toggle');
  const mobileMenu = document.getElementById('mobile-menu');
  if (navToggle && mobileMenu) {
    navToggle.addEventListener('click', () => {
      const open = mobileMenu.classList.toggle('hidden') === false;
      navToggle.setAttribute('aria-expanded', String(open));
    });
    mobileMenu.querySelectorAll('a').forEach((link) => {
      link.addEventListener('click', () => {
        mobileMenu.classList.add('hidden');
        navToggle.setAttribute('aria-expanded', 'false');
      });
    });
  }

  // Fallback modal helpers (only used if no APK URL is available)
  const modal = document.getElementById('download-modal');
  const modalClose = document.getElementById('modal-close');
  const modalOk = document.getElementById('modal-ok');
  const modalText = document.getElementById('download-modal-text');
  let downloadUrl = '/download/kuhadala.apk';

  function closeModal() {
    if (modal) modal.classList.add('hidden');
  }

  function openModal() {
    if (modal) modal.classList.remove('hidden');
  }

  if (modalClose) modalClose.addEventListener('click', closeModal);
  if (modalOk) modalOk.addEventListener('click', closeModal);
  if (modal) {
    modal.addEventListener('click', (e) => {
      if (e.target === modal) closeModal();
    });
  }
  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') closeModal();
  });

  function applyDownloadUrl(url) {
    downloadUrl = url || '';
    const isExternal = /^https?:\/\//i.test(downloadUrl);
    document.querySelectorAll('.js-download-cta').forEach((el) => {
      if (!downloadUrl) {
        el.setAttribute('href', '#download-modal');
        el.removeAttribute('download');
        el.removeAttribute('target');
        el.removeAttribute('rel');
        return;
      }
      el.setAttribute('href', downloadUrl);
      if (isExternal) {
        el.removeAttribute('download');
        el.setAttribute('target', '_blank');
        el.setAttribute('rel', 'noopener noreferrer');
      } else {
        el.setAttribute('download', 'kuhadala.apk');
        el.removeAttribute('target');
        el.removeAttribute('rel');
      }
    });
  }

  document.querySelectorAll('.js-download-cta').forEach((el) => {
    el.addEventListener('click', (e) => {
      if (downloadUrl) return;
      e.preventDefault();
      openModal();
    });
  });

  const FALLBACK_APK_URL = 'https://kuhadala.vercel.app/download/kuhadala.apk';

  // Load bundled APK metadata (works with backend; falls back to Vercel-hosted Release APK)
  fetch('/api/v1/apk-info')
    .then((r) => (r.ok ? r.json() : null))
    .then((apk) => {
      if (!apk) {
        return fetch('/download/kuhadala.apk', { method: 'HEAD' })
          .then((r) => {
            if (!r.ok) applyDownloadUrl(FALLBACK_APK_URL);
          })
          .catch(() => applyDownloadUrl(FALLBACK_APK_URL));
      }
      if (apk.available && apk.downloadUrl) {
        applyDownloadUrl(apk.downloadUrl);
        const sizeLabel = formatMegabytes(apk.sizeBytes);
        if (sizeLabel) {
          document.querySelectorAll('.js-apk-size').forEach((el) => {
            el.textContent = sizeLabel;
          });
        }
        if (apk.fileName) {
          document.querySelectorAll('.js-apk-filename').forEach((el) => {
            el.textContent = apk.fileName;
          });
        }
        if (apk.versionName) {
          document.querySelectorAll('.js-apk-version').forEach((el) => {
            el.textContent = 'v' + apk.versionName;
          });
        }
      } else {
        applyDownloadUrl(FALLBACK_APK_URL);
      }
    })
    .catch(() => {
      applyDownloadUrl(FALLBACK_APK_URL);
    });

  // Load live configuration from /api/v1/app-config
  fetch('/api/v1/app-config')
    .then((r) => (r.ok ? r.json() : null))
    .then((cfg) => {
      if (!cfg) return;

      if (typeof cfg.defaultMinOrderCentavos === 'number') {
        const el = document.getElementById('min-order-value');
        if (el) el.textContent = formatPeso(cfg.defaultMinOrderCentavos);
      }

      if (typeof cfg.pabiliServiceFeeCentavos === 'number') {
        const feeStr = formatPeso(cfg.pabiliServiceFeeCentavos);
        const el1 = document.getElementById('pabili-fee-value');
        const el2 = document.getElementById('pabili-fee-text');
        if (el1) el1.textContent = feeStr;
        if (el2) el2.textContent = feeStr;
      }

      const trustFee = document.getElementById('trust-fee');
      if (trustFee && typeof cfg.baseDeliveryFeeCentavos === 'number') {
        const baseKm = cfg.baseDeliveryDistanceKm ?? 3;
        const extraKm = typeof cfg.extraKmFeeCentavos === 'number' ? formatPeso(cfg.extraKmFeeCentavos) : '₱10.00';
        trustFee.textContent = formatPeso(cfg.baseDeliveryFeeCentavos) + ' first ' + baseKm + ' km (+' + extraKm + '/km)';
      }

      const trustPayment = document.getElementById('trust-payment');
      if (trustPayment && cfg.gcash && cfg.gcash.enabled === false) {
        trustPayment.textContent = 'Cash on Delivery (COD)';
      }

      if (cfg.androidDownloadUrl && typeof cfg.androidDownloadUrl === 'string') {
        const configuredUrl = cfg.androidDownloadUrl.trim();
        if (configuredUrl) {
          applyDownloadUrl(configuredUrl);
        }
      }

      if (cfg.supportPhone) {
        const phoneEl = document.getElementById('footer-phone');
        if (phoneEl) {
          phoneEl.textContent = cfg.supportPhone;
          phoneEl.setAttribute('href', 'tel:' + cfg.supportPhone.replace(/\s+/g, ''));
        }
        if (modalText && !downloadUrl) {
          modalText.textContent =
            'The Kuhadala Android APK link is being prepared for our Poblacion, Monkayo pilot. Contact us at ' +
            cfg.supportPhone +
            ' to get early access.';
        }
      }

      if (cfg.supportFacebookUrl) {
        const fbEl = document.getElementById('footer-fb');
        if (fbEl) fbEl.setAttribute('href', cfg.supportFacebookUrl);
      }

      if (cfg.latestAndroidVersionCode) {
        const verEl = document.getElementById('footer-version');
        if (verEl) verEl.textContent = 'Android build v' + cfg.latestAndroidVersionCode;
      }
    })
    .catch(() => {
      // Keep graceful static defaults when offline
    });

  // Load active service areas from /api/v1/service-areas
  fetch('/api/v1/service-areas')
    .then((r) => (r.ok ? r.json() : null))
    .then((data) => {
      if (!data || !Array.isArray(data.items) || data.items.length === 0) return;

      const listEl = document.getElementById('barangay-list');
      if (listEl) {
        listEl.innerHTML = '';
        data.items.forEach((area) => {
          const pill = document.createElement('div');
          pill.className = 'rate-pill';

          const title = document.createElement('strong');
          title.textContent = 'Barangay ' + area.barangay;

          const fee = document.createElement('span');
          fee.className = 'rate-pill-val money';
          fee.textContent = formatPeso(area.deliveryFeeCentavos) + ' delivery';

          pill.appendChild(title);
          pill.appendChild(fee);
          listEl.appendChild(pill);
        });
      }

      const trustFee = document.getElementById('trust-fee');
      if (trustFee && data.items.length === 1) {
        trustFee.textContent = formatPeso(data.items[0].deliveryFeeCentavos) + ' flat delivery';
      }
    })
    .catch(() => {
      // Keep graceful static defaults when offline
    });
})();

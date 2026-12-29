(async function () {
  const select = document.getElementById('serviceAreaId');
  const form = document.getElementById('partner-form');
  const btn = document.getElementById('submit-btn');
  const alertBox = document.getElementById('alert');
  const formCard = document.getElementById('form-card');
  const doneCard = document.getElementById('done-card');
  const doneText = document.getElementById('done-text');
  const anotherBtn = document.getElementById('another-btn');

  function showAlert(msg, kind) {
    alertBox.textContent = msg;
    alertBox.className = 'alert alert-' + kind;
  }

  function clearFieldErrors() {
    document.querySelectorAll('.field-err').forEach((el) => {
      el.textContent = '';
    });
  }

  function showFieldErrors(fields) {
    if (!fields) return;
    for (const [k, msg] of Object.entries(fields)) {
      const el = document.querySelector(`.field-err[data-err="${k}"]`);
      if (el) el.textContent = msg;
    }
  }

  try {
    const res = await fetch('/api/v1/service-areas');
    const data = await res.json();
    select.innerHTML = '';
    for (const area of data.items || []) {
      const opt = document.createElement('option');
      opt.value = area.id;
      opt.textContent = `Brgy. ${area.barangay}, ${area.municipality}`;
      select.appendChild(opt);
    }
    if (!select.options.length) {
      select.innerHTML = '<option value="">No active service areas yet</option>';
    }
  } catch {
    select.innerHTML = '<option value="">Could not load barangays</option>';
  }

  anotherBtn?.addEventListener('click', () => {
    form.reset();
    clearFieldErrors();
    alertBox.className = 'alert hidden';
    doneCard.classList.add('hidden');
    formCard.classList.remove('hidden');
  });

  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    alertBox.className = 'alert hidden';
    clearFieldErrors();
    btn.disabled = true;
    btn.textContent = 'Submitting…';
    const fd = new FormData(form);
    const body = {
      storeName: fd.get('storeName'),
      ownerName: fd.get('ownerName'),
      email: fd.get('email'),
      phone: fd.get('phone'),
      serviceAreaId: fd.get('serviceAreaId') || null,
      addressLine: fd.get('addressLine'),
      description: fd.get('description') || null,
      message: fd.get('message') || null,
    };
    try {
      const res = await fetch('/api/v1/partners/apply', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body),
      });
      const data = await res.json();
      if (!res.ok) {
        showFieldErrors(data?.error?.details?.fields);
        showAlert(data?.error?.message || 'Please check the highlighted fields and try again.', 'error');
        return;
      }
      formCard.classList.add('hidden');
      doneCard.classList.remove('hidden');
      doneText.textContent = `Thank you! Your application for "${data.storeName}" has been submitted.`;
    } catch {
      showAlert('Network error. Please check your connection and try again.', 'error');
    } finally {
      btn.disabled = false;
      btn.textContent = 'Submit partner application';
    }
  });
})();

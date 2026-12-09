import './style.css';

const toastEl = document.getElementById('toast');
let toastTimer = 0;

function showToast(message) {
  if (!toastEl) return;
  toastEl.textContent = message;
  toastEl.classList.add('is-visible');
  clearTimeout(toastTimer);
  toastTimer = window.setTimeout(() => {
    toastEl.classList.remove('is-visible');
  }, 2600);
}

// IP copy triggers
fetch('https://vordex-khmn.onrender.com/health').catch(() => {});
document.querySelectorAll('.copy-ip-btn').forEach((btn) => {
  btn.addEventListener('click', async () => {
    const ip = btn.getAttribute('data-ip') || 'play.vordex-polit.ru';
    try {
      await navigator.clipboard.writeText(ip);
      showToast(`IP скопирован: ${ip}`);
    } catch {
      showToast(`Адрес сервера: ${ip}`);
    }
  });
});

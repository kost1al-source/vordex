import './style.css';
import { VEHICLES } from './data/vehicles.js';
import { createHangarScene } from './hangar3d.js';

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

// 3D Hangar initialization
const canvas = document.getElementById('hangar-canvas');
const unitCodeEl = document.getElementById('stage-unit-code');
const factoryBadgeEl = document.getElementById('stage-factory-badge');
const unitNameEl = document.getElementById('unit-name');
const unitRoleEl = document.getElementById('unit-role');
const unitPackEl = document.getElementById('unit-pack');
const unitSummaryEl = document.getElementById('unit-summary');
const unitSpecsEl = document.getElementById('unit-specs');
const unitArmamentEl = document.getElementById('unit-armament');
const combatBtn = document.getElementById('toggle-combat');
const rotateBtn = document.getElementById('toggle-rotate');
const wireframeBtn = document.getElementById('toggle-wireframe');
const resetBtn = document.getElementById('reset-camera');

let hangar = null;
if (canvas) {
  try {
    hangar = createHangarScene(canvas, VEHICLES[0].id);
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      hangar.setAutoRotate(false);
      rotateBtn?.classList.remove('is-active');
      rotateBtn?.setAttribute('aria-pressed', 'false');
    }
  } catch (err) {
    console.warn('WebGL init failed:', err);
  }
}

function renderDossier(unit) {
  if (unitCodeEl) unitCodeEl.textContent = unit.code;
  if (factoryBadgeEl) factoryBadgeEl.textContent = unit.factory;
  if (unitNameEl) unitNameEl.textContent = unit.name;
  if (unitRoleEl) unitRoleEl.textContent = unit.role;
  if (unitPackEl) unitPackEl.textContent = unit.pack;
  if (unitSummaryEl) unitSummaryEl.textContent = unit.summary;
  if (unitArmamentEl) unitArmamentEl.textContent = unit.armament;
  if (combatBtn) combatBtn.textContent = unit.actionLabel || 'Боевой ход';

  if (unitSpecsEl) {
    unitSpecsEl.innerHTML = '';
    for (const spec of unit.stats) {
      const box = document.createElement('div');
      box.className = 'spec-box';
      const label = document.createElement('span');
      label.className = 'spec-label';
      label.textContent = spec.label;
      const value = document.createElement('span');
      value.className = 'spec-value';
      value.textContent = spec.value;
      box.append(label, value);
      unitSpecsEl.appendChild(box);
    }
  }
}

renderDossier(VEHICLES[0]);

document.querySelectorAll('.unit-tab').forEach((tab) => {
  tab.addEventListener('click', () => {
    const id = tab.getAttribute('data-unit');
    const unit = VEHICLES.find((v) => v.id === id);
    if (!unit) return;

    document.querySelectorAll('.unit-tab').forEach((t) => {
      t.classList.remove('is-active');
      t.setAttribute('aria-selected', 'false');
    });
    tab.classList.add('is-active');
    tab.setAttribute('aria-selected', 'true');

    renderDossier(unit);
    if (hangar) {
      hangar.setVehicle(unit.id);
    }
  });
});

let autoRotate = !window.matchMedia('(prefers-reduced-motion: reduce)').matches;
let combatActive = true;
let wireframe = false;

rotateBtn?.addEventListener('click', () => {
  autoRotate = !autoRotate;
  rotateBtn.classList.toggle('is-active', autoRotate);
  rotateBtn.setAttribute('aria-pressed', String(autoRotate));
  hangar?.setAutoRotate(autoRotate);
});

combatBtn?.addEventListener('click', () => {
  combatActive = !combatActive;
  combatBtn.classList.toggle('is-active', combatActive);
  combatBtn.setAttribute('aria-pressed', String(combatActive));
  hangar?.setCombatActive(combatActive);
});

wireframeBtn?.addEventListener('click', () => {
  wireframe = !wireframe;
  wireframeBtn.classList.toggle('is-active', wireframe);
  wireframeBtn.setAttribute('aria-pressed', String(wireframe));
  hangar?.setWireframe(wireframe);
});

resetBtn?.addEventListener('click', () => {
  hangar?.resetCamera();
});

window.addEventListener('beforeunload', () => {
  hangar?.dispose();
});

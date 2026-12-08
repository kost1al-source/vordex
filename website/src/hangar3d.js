import * as THREE from 'three';
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js';
import { RoomEnvironment } from 'three/examples/jsm/environments/RoomEnvironment.js';
import { loadBedrockVehicle } from './bedrockLoader.js';

const BEDROCK_ASSETS = {
  m1a2: {
    geo: '/models/m_1a_2.geo.json',
    tex: '/models/m_1a_2.png'
  },
  ah64: {
    geo: '/models/ah_64.geo.json',
    tex: '/models/ah_64.png'
  },
  himars: {
    geo: '/models/m142_himars.geo.json',
    tex: '/models/m142_himars.png'
  },
  btr4: {
    geo: '/models/btr4.geo.json',
    tex: '/models/btr4.png'
  }
};

function attachBedrockAnimator(id, loaded) {
  const { root, bones } = loaded;
  if (id === 'ah64') {
    const mainRotor = bones.propeller;
    const tailRotor = bones.tailPropeller || bones.tailPropeller2;
    const noseTurret = bones.turret;
    const base = bones.base || root.children[0];
    const baseRestX = base ? base.rotation.x : 0;
    const baseRestY = base ? base.position.y : 0;
    return {
      root,
      isProcedural: false,
      update(elapsed, dt, combatActive) {
        const spin = combatActive ? 16 : 2.2;
        if (mainRotor) mainRotor.rotation.y += dt * spin;
        if (tailRotor) tailRotor.rotation.x += dt * spin * 1.35;
        if (noseTurret) {
          noseTurret.rotation.y = combatActive
            ? Math.sin(elapsed * 1.4) * 0.45
            : THREE.MathUtils.lerp(noseTurret.rotation.y, 0, 0.08);
        }
        if (base) {
          if (combatActive) {
            base.position.y = baseRestY + 0.18 + Math.sin(elapsed * 2.1) * 0.1;
            base.rotation.x = baseRestX - 0.04 + Math.sin(elapsed * 1.3) * 0.02;
          } else {
            base.position.y = THREE.MathUtils.lerp(base.position.y, baseRestY, 0.08);
            base.rotation.x = THREE.MathUtils.lerp(base.rotation.x, baseRestX, 0.08);
          }
        }
      }
    };
  }

  if (id === 'himars') {
    const turret = bones.turret;
    const barrel = bones.barrel;
    const baseRotY = turret ? turret.rotation.y : 0;
    const basePitchX = barrel ? barrel.rotation.x : 0;
    return {
      root,
      isProcedural: false,
      update(elapsed, _dt, combatActive) {
        if (turret) {
          turret.rotation.y = combatActive
            ? baseRotY + Math.sin(elapsed * 0.65) * 0.38
            : THREE.MathUtils.lerp(turret.rotation.y, baseRotY, 0.08);
        }
        if (barrel) {
          barrel.rotation.x = combatActive
            ? basePitchX + 0.42 + Math.sin(elapsed * 1.1) * 0.06
            : THREE.MathUtils.lerp(barrel.rotation.x, basePitchX + 0.18, 0.08);
        }
      }
    };
  }

  const turret = bones.turret;
  const barrel = bones.barrel;
  const baseYaw = turret ? turret.rotation.y : 0;
  const basePitch = barrel ? barrel.rotation.x : 0;
  return {
    root,
    isProcedural: false,
    update(elapsed, _dt, combatActive) {
      if (turret) {
        turret.rotation.y = combatActive
          ? baseYaw + Math.sin(elapsed * 0.85) * 0.52
          : THREE.MathUtils.lerp(turret.rotation.y, baseYaw + 0.18, 0.08);
      }
      if (barrel) {
        barrel.rotation.x = combatActive
          ? basePitch + 0.08 + Math.sin(elapsed * 1.4) * 0.05
          : THREE.MathUtils.lerp(barrel.rotation.x, basePitch + 0.03, 0.08);
      }
    }
  };
}

function makeMaterials() {
  return {
    hull: new THREE.MeshStandardMaterial({
      color: 0x3a4048,
      metalness: 0.62,
      roughness: 0.42
    }),
    armorDark: new THREE.MeshStandardMaterial({
      color: 0x1d2229,
      metalness: 0.7,
      roughness: 0.48
    }),
    armorOlive: new THREE.MeshStandardMaterial({
      color: 0x454d43,
      metalness: 0.45,
      roughness: 0.56
    }),
    steel: new THREE.MeshStandardMaterial({
      color: 0xb9c3d0,
      metalness: 0.88,
      roughness: 0.24
    }),
    rubber: new THREE.MeshStandardMaterial({
      color: 0x14161a,
      metalness: 0.15,
      roughness: 0.85
    }),
    glass: new THREE.MeshPhysicalMaterial({
      color: 0x6788a8,
      metalness: 0.25,
      roughness: 0.1,
      transmission: 0.35,
      transparent: true,
      opacity: 0.85
    }),
    opticGlow: new THREE.MeshStandardMaterial({
      color: 0xe8ba58,
      emissive: 0xd4a94a,
      emissiveIntensity: 1.5,
      metalness: 0.3,
      roughness: 0.2
    }),
    missileTip: new THREE.MeshStandardMaterial({
      color: 0xc2cbd6,
      metalness: 0.82,
      roughness: 0.26
    })
  };
}

function addBox(parent, w, h, d, mat, x = 0, y = 0, z = 0, rx = 0, ry = 0, rz = 0) {
  const mesh = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), mat);
  mesh.position.set(x, y, z);
  mesh.rotation.set(rx, ry, rz);
  mesh.castShadow = true;
  mesh.receiveShadow = true;
  parent.add(mesh);
  return mesh;
}

function addCylinder(parent, rt, rb, h, seg, mat, x = 0, y = 0, z = 0, rx = 0, ry = 0, rz = 0) {
  const mesh = new THREE.Mesh(new THREE.CylinderGeometry(rt, rb, h, seg), mat);
  mesh.position.set(x, y, z);
  mesh.rotation.set(rx, ry, rz);
  mesh.castShadow = true;
  mesh.receiveShadow = true;
  parent.add(mesh);
  return mesh;
}

function buildAbrams(mats) {
  const root = new THREE.Group();

  // Tracks & side skirts
  for (const side of [-1, 1]) {
    const sx = side * 0.98;
    addBox(root, 0.44, 0.46, 3.65, mats.rubber, sx, 0.28, 0.02);
    addBox(root, 0.48, 0.36, 3.55, mats.armorOlive, side * 1.03, 0.46, 0.02);
    for (let i = -3; i <= 3; i++) {
      addCylinder(root, 0.2, 0.2, 0.46, 14, mats.armorDark, sx, 0.21, i * 0.5, 0, 0, Math.PI / 2);
      addCylinder(root, 0.1, 0.1, 0.48, 10, mats.steel, sx, 0.21, i * 0.5, 0, 0, Math.PI / 2);
    }
  }

  // Main sloped chassis
  addBox(root, 1.56, 0.52, 3.45, mats.armorOlive, 0, 0.52, 0);
  addBox(root, 1.54, 0.24, 0.85, mats.armorOlive, 0, 0.56, 1.88, -0.32, 0, 0); // front glacis
  addBox(root, 1.5, 0.36, 0.6, mats.armorDark, 0, 0.68, -1.52); // engine deck
  addBox(root, 1.1, 0.05, 0.48, mats.steel, 0, 0.87, -1.48); // exhaust grill

  // Rotating turret
  const turret = new THREE.Group();
  turret.position.set(0, 0.84, -0.05);
  root.add(turret);

  addBox(turret, 1.48, 0.44, 1.95, mats.armorOlive, 0, 0.22, -0.15);
  addBox(turret, 1.24, 0.42, 0.62, mats.armorOlive, 0, 0.2, 0.92, -0.35, 0, 0); // turret cheek wedge
  addBox(turret, 1.56, 0.32, 1.05, mats.armorDark, 0, 0.24, -0.82); // bustle rack

  // Side ERA / stowage
  addBox(turret, 0.14, 0.3, 1.5, mats.hull, -0.8, 0.22, -0.2);
  addBox(turret, 0.14, 0.3, 1.5, mats.hull, 0.8, 0.22, -0.2);

  // Gun barrel assembly (pitchable)
  const barrelPivot = new THREE.Group();
  barrelPivot.position.set(0, 0.24, 1.02);
  turret.add(barrelPivot);

  addBox(barrelPivot, 0.34, 0.28, 0.38, mats.armorDark, 0, 0, 0.08);
  addCylinder(barrelPivot, 0.068, 0.075, 2.35, 16, mats.armorOlive, 0, 0, 1.25, Math.PI / 2, 0, 0);
  addCylinder(barrelPivot, 0.105, 0.105, 0.38, 16, mats.hull, 0, 0, 1.05, Math.PI / 2, 0, 0); // bore evacuator
  addCylinder(barrelPivot, 0.052, 0.052, 0.08, 16, mats.armorDark, 0, 0, 2.43, Math.PI / 2, 0, 0);

  // Optics & M2 CROWS
  addBox(turret, 0.22, 0.18, 0.24, mats.armorDark, 0.42, 0.49, 0.48);
  addBox(turret, 0.14, 0.09, 0.04, mats.opticGlow, 0.42, 0.5, 0.61); // gunner sight
  addCylinder(turret, 0.24, 0.24, 0.14, 12, mats.armorDark, -0.38, 0.5, -0.15);
  addCylinder(turret, 0.025, 0.025, 0.65, 8, mats.steel, -0.38, 0.65, 0.16, Math.PI / 2, 0, 0);

  // Smoke dischargers
  addBox(turret, 0.12, 0.12, 0.24, mats.steel, -0.78, 0.32, 0.55, -0.4, -0.35, 0);
  addBox(turret, 0.12, 0.12, 0.24, mats.steel, 0.78, 0.32, 0.55, -0.4, 0.35, 0);

  return {
    root,
    update(elapsed, _dt, combatActive) {
      if (combatActive) {
        turret.rotation.y = Math.sin(elapsed * 0.95) * 0.58;
        barrelPivot.rotation.x = -0.06 - Math.sin(elapsed * 1.4) * 0.05;
      } else {
        turret.rotation.y = THREE.MathUtils.lerp(turret.rotation.y, 0.22, 0.06);
        barrelPivot.rotation.x = THREE.MathUtils.lerp(barrelPivot.rotation.x, -0.03, 0.06);
      }
    }
  };
}

function buildApache(mats) {
  const root = new THREE.Group();
  const airframe = new THREE.Group();
  airframe.position.set(0, 0.85, 0);
  root.add(airframe);

  // Tandem fuselage
  addBox(airframe, 0.74, 0.68, 2.75, mats.armorDark, 0, 0.2, 0.15);
  addBox(airframe, 0.62, 0.46, 0.95, mats.armorDark, 0, 0.12, 1.85, 0.2, 0, 0); // nose taper
  addBox(airframe, 0.54, 0.42, 0.9, mats.glass, 0, 0.58, 0.75, 0.18, 0, 0); // canopy front
  addBox(airframe, 0.56, 0.42, 0.9, mats.glass, 0, 0.68, 0.05, -0.05, 0, 0); // canopy rear

  // Engine nacelles
  addBox(airframe, 0.34, 0.36, 1.45, mats.hull, -0.5, 0.46, -0.25);
  addBox(airframe, 0.34, 0.36, 1.45, mats.hull, 0.5, 0.46, -0.25);
  addCylinder(airframe, 0.13, 0.14, 0.28, 12, mats.steel, -0.5, 0.46, -1.0, Math.PI / 2, 0, 0);
  addCylinder(airframe, 0.13, 0.14, 0.28, 12, mats.steel, 0.5, 0.46, -1.0, Math.PI / 2, 0, 0);

  // Tail boom + horizontal/vertical stabilizers
  addBox(airframe, 0.26, 0.34, 2.55, mats.armorDark, 0, 0.28, -2.35);
  addBox(airframe, 0.14, 0.85, 0.42, mats.armorDark, 0, 0.62, -3.45, -0.25, 0, 0);
  addBox(airframe, 1.35, 0.07, 0.35, mats.hull, 0, 0.26, -3.35);

  // Stub wings + Hellfire racks + Rocket pods
  for (const side of [-1, 1]) {
    addBox(airframe, 1.28, 0.09, 0.58, mats.hull, side * 0.95, 0.12, 0.08, 0, 0, -side * 0.05);
    addCylinder(airframe, 0.13, 0.13, 0.72, 12, mats.armorOlive, side * 0.92, -0.04, 0.12, Math.PI / 2, 0, 0); // Hydra pod
    addBox(airframe, 0.26, 0.2, 0.65, mats.armorDark, side * 1.42, -0.02, 0.05);
    addCylinder(airframe, 0.036, 0.036, 0.82, 10, mats.missileTip, side * 1.36, -0.1, 0.14, Math.PI / 2, 0, 0);
    addCylinder(airframe, 0.036, 0.036, 0.82, 10, mats.missileTip, side * 1.48, -0.1, 0.14, Math.PI / 2, 0, 0);
  }

  // Landing gear
  for (const side of [-1, 1]) {
    addBox(airframe, 0.07, 0.65, 0.08, mats.steel, side * 0.52, -0.34, 0.68, 0, 0, side * 0.25);
    addCylinder(airframe, 0.16, 0.16, 0.1, 12, mats.rubber, side * 0.62, -0.66, 0.68, 0, 0, Math.PI / 2);
  }
  addCylinder(airframe, 0.1, 0.1, 0.08, 10, mats.rubber, 0, -0.25, -3.25, 0, 0, Math.PI / 2);

  // Nose TADS + 30mm M230
  addBox(airframe, 0.34, 0.3, 0.36, mats.armorDark, 0, 0.08, 2.38);
  addBox(airframe, 0.2, 0.12, 0.05, mats.opticGlow, 0, 0.1, 2.57);
  const gun = new THREE.Group();
  gun.position.set(0, -0.22, 1.15);
  airframe.add(gun);
  addBox(gun, 0.22, 0.16, 0.34, mats.armorDark, 0, 0, 0);
  addCylinder(gun, 0.028, 0.032, 0.85, 10, mats.steel, 0, -0.02, 0.45, Math.PI / 2, 0, 0);

  // Main 4-blade rotor + Longbow mast
  addCylinder(airframe, 0.1, 0.12, 0.42, 12, mats.steel, 0, 0.82, 0.08);
  const mainRotor = new THREE.Group();
  mainRotor.position.set(0, 1.04, 0.08);
  airframe.add(mainRotor);
  for (let i = 0; i < 4; i++) {
    const bladeWrap = new THREE.Group();
    bladeWrap.rotation.y = (i * Math.PI) / 2;
    addBox(bladeWrap, 2.45, 0.025, 0.19, mats.armorDark, 1.28, 0, 0, 0.05, 0, 0);
    addBox(bladeWrap, 0.3, 0.028, 0.19, mats.opticGlow, 2.38, 0.002, 0);
    mainRotor.add(bladeWrap);
  }
  addCylinder(mainRotor, 0.24, 0.24, 0.14, 14, mats.hull, 0, 0.14, 0); // Longbow radar dome

  // Tail rotor
  const tailRotor = new THREE.Group();
  tailRotor.position.set(0.18, 0.78, -3.52);
  airframe.add(tailRotor);
  addBox(tailRotor, 0.03, 0.92, 0.1, mats.armorDark, 0, 0, 0, 0.4, 0, 0);
  addBox(tailRotor, 0.03, 0.1, 0.92, mats.armorDark, 0, 0, 0, -0.4, 0, 0);

  return {
    root,
    update(elapsed, dt, combatActive) {
      const spinSpeed = combatActive ? 16 : 2.2;
      mainRotor.rotation.y += dt * spinSpeed;
      tailRotor.rotation.x += dt * spinSpeed * 1.4;
      if (combatActive) {
        airframe.position.y = 0.98 + Math.sin(elapsed * 2.2) * 0.09;
        airframe.rotation.x = 0.05 + Math.sin(elapsed * 1.2) * 0.03;
        gun.rotation.y = Math.sin(elapsed * 1.6) * 0.42;
      } else {
        airframe.position.y = THREE.MathUtils.lerp(airframe.position.y, 0.85, 0.06);
        airframe.rotation.x = THREE.MathUtils.lerp(airframe.rotation.x, 0, 0.06);
        gun.rotation.y = THREE.MathUtils.lerp(gun.rotation.y, 0, 0.06);
      }
    }
  };
}

function buildHimars(mats) {
  const root = new THREE.Group();

  // 6x6 chassis & wheels
  addBox(root, 1.22, 0.22, 4.15, mats.armorDark, 0, 0.56, 0);
  const wheelZ = [1.45, -0.55, -1.48];
  for (const z of wheelZ) {
    for (const side of [-1, 1]) {
      addCylinder(root, 0.36, 0.36, 0.3, 16, mats.rubber, side * 0.74, 0.36, z, 0, 0, Math.PI / 2);
      addCylinder(root, 0.19, 0.19, 0.32, 12, mats.steel, side * 0.74, 0.36, z, 0, 0, Math.PI / 2);
    }
  }

  // Armored FMTV cab
  addBox(root, 1.48, 0.92, 1.42, mats.armorOlive, 0, 1.12, 1.25);
  addBox(root, 1.38, 0.36, 0.08, mats.glass, 0, 1.26, 1.96); // armored windshield
  addBox(root, 0.18, 0.14, 0.06, mats.opticGlow, -0.5, 0.88, 1.97);
  addBox(root, 0.18, 0.14, 0.06, mats.opticGlow, 0.5, 0.88, 1.97);

  // Rotating launcher turntable + elevating GMLRS 6-pack pod
  const launcherYaw = new THREE.Group();
  launcherYaw.position.set(0, 0.72, -0.92);
  root.add(launcherYaw);

  addCylinder(launcherYaw, 0.54, 0.58, 0.16, 16, mats.armorDark, 0, 0.06, 0);
  const launcherPitch = new THREE.Group();
  launcherPitch.position.set(0, 0.34, -0.2);
  launcherYaw.add(launcherPitch);

  // Pod frame + 6 rocket tubes
  addBox(launcherPitch, 1.18, 0.86, 2.22, mats.armorOlive, 0, 0.36, 0.25);
  for (let row = 0; row < 2; row++) {
    for (let col = -1; col <= 1; col++) {
      const rx = col * 0.32;
      const ry = 0.2 + row * 0.34;
      addCylinder(launcherPitch, 0.125, 0.125, 2.28, 12, mats.armorDark, rx, ry, 0.25, Math.PI / 2, 0, 0);
      addCylinder(launcherPitch, 0.1, 0.1, 0.1, 12, mats.opticGlow, rx, ry, 1.39, Math.PI / 2, 0, 0);
    }
  }

  return {
    root,
    update(elapsed, _dt, combatActive) {
      if (combatActive) {
        launcherYaw.rotation.y = Math.sin(elapsed * 0.7) * 0.45;
        launcherPitch.rotation.x = -0.58 + Math.sin(elapsed * 1.1) * 0.08;
      } else {
        launcherYaw.rotation.y = THREE.MathUtils.lerp(launcherYaw.rotation.y, 0.12, 0.06);
        launcherPitch.rotation.x = THREE.MathUtils.lerp(launcherPitch.rotation.x, -0.34, 0.06);
      }
    }
  };
}

function buildBtr4(mats) {
  const root = new THREE.Group();

  // 8x8 wheels
  const axles = [1.45, 0.48, -0.52, -1.48];
  for (const z of axles) {
    for (const side of [-1, 1]) {
      addCylinder(root, 0.34, 0.34, 0.28, 16, mats.rubber, side * 0.78, 0.34, z, 0, 0, Math.PI / 2);
      addCylinder(root, 0.18, 0.18, 0.3, 12, mats.steel, side * 0.78, 0.34, z, 0, 0, Math.PI / 2);
    }
  }

  // Amphibious 8x8 armored hull
  addBox(root, 1.46, 0.62, 3.85, mats.hull, 0, 0.74, 0);
  addBox(root, 1.4, 0.44, 0.75, mats.hull, 0, 0.78, 1.98, -0.42, 0, 0); // sloped front nose
  addBox(root, 1.24, 0.22, 0.16, mats.armorDark, 0, 0.56, 2.38, 0.25, 0, 0); // trim vane
  addBox(root, 1.38, 0.34, 1.35, mats.armorDark, 0, 1.06, -0.95); // troop compartment roof

  // Viewports
  addBox(root, 0.24, 0.09, 0.04, mats.opticGlow, -0.32, 0.96, 2.02);
  addBox(root, 0.24, 0.09, 0.04, mats.opticGlow, 0.32, 0.96, 2.02);

  // Unmanned Parus / LAV 30mm combat module
  const turret = new THREE.Group();
  turret.position.set(0, 1.08, 0.32);
  root.add(turret);

  addBox(turret, 0.94, 0.38, 1.06, mats.armorOlive, 0, 0.18, 0);
  addBox(turret, 0.2, 0.16, 0.22, mats.armorDark, 0.26, 0.44, 0.25);
  addBox(turret, 0.14, 0.09, 0.04, mats.opticGlow, 0.26, 0.44, 0.37);

  // 30mm autocannon
  addCylinder(turret, 0.032, 0.038, 1.65, 12, mats.steel, 0, 0.22, 1.12, Math.PI / 2, 0, 0);
  addCylinder(turret, 0.05, 0.05, 0.18, 12, mats.armorDark, 0, 0.22, 1.95, Math.PI / 2, 0, 0);

  // Twin ATGM pod on side
  addBox(turret, 0.2, 0.34, 0.85, mats.armorDark, -0.62, 0.24, -0.05);
  addCylinder(turret, 0.06, 0.06, 0.88, 10, mats.missileTip, -0.62, 0.32, 0.02, Math.PI / 2, 0, 0);
  addCylinder(turret, 0.06, 0.06, 0.88, 10, mats.missileTip, -0.62, 0.16, 0.02, Math.PI / 2, 0, 0);

  return {
    root,
    update(elapsed, _dt, combatActive) {
      if (combatActive) {
        turret.rotation.y = Math.sin(elapsed * 1.15) * 0.72;
      } else {
        turret.rotation.y = THREE.MathUtils.lerp(turret.rotation.y, -0.25, 0.06);
      }
    }
  };
}

export function createHangarScene(canvas, initialVehicleId = 'm1a2') {
  const renderer = new THREE.WebGLRenderer({
    canvas,
    antialias: true,
    alpha: true,
    powerPreference: 'high-performance'
  });
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
  renderer.shadowMap.enabled = true;
  renderer.shadowMap.type = THREE.PCFSoftShadowMap;
  renderer.toneMapping = THREE.ACESFilmicToneMapping;
  renderer.toneMappingExposure = 1.15;
  renderer.outputColorSpace = THREE.SRGBColorSpace;

  const scene = new THREE.Scene();

  const pmrem = new THREE.PMREMGenerator(renderer);
  const envTex = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;
  scene.environment = envTex;

  const camera = new THREE.PerspectiveCamera(40, 16 / 9, 0.1, 100);
  camera.position.set(5.4, 3.0, 5.9);

  const controls = new OrbitControls(camera, canvas);
  controls.enableDamping = true;
  controls.dampingFactor = 0.06;
  controls.enablePan = false;
  controls.minDistance = 3.4;
  controls.maxDistance = 12.0;
  controls.maxPolarAngle = Math.PI * 0.485;
  controls.target.set(0, 0.7, 0);
  controls.autoRotate = true;
  controls.autoRotateSpeed = 1.15;

  // Studio tactical lighting
  scene.add(new THREE.AmbientLight(0xd7e1f0, 0.35));

  const keyLight = new THREE.DirectionalLight(0xfff4de, 2.1);
  keyLight.position.set(6, 9, 6);
  keyLight.castShadow = true;
  keyLight.shadow.mapSize.set(1024, 1024);
  keyLight.shadow.camera.near = 1;
  keyLight.shadow.camera.far = 25;
  const d = 4.5;
  keyLight.shadow.camera.left = -d;
  keyLight.shadow.camera.right = d;
  keyLight.shadow.camera.top = d;
  keyLight.shadow.camera.bottom = -d;
  keyLight.shadow.bias = -0.0005;
  scene.add(keyLight);

  const rimLight = new THREE.DirectionalLight(0x7ca6d8, 1.35);
  rimLight.position.set(-7, 4, -5);
  scene.add(rimLight);

  // Turntable floor & radar rings
  const floorGroup = new THREE.Group();
  const disc = new THREE.Mesh(
    new THREE.CylinderGeometry(3.45, 3.55, 0.1, 48),
    new THREE.MeshStandardMaterial({ color: 0x0e1219, metalness: 0.5, roughness: 0.7 })
  );
  disc.position.y = -0.05;
  disc.receiveShadow = true;
  floorGroup.add(disc);

  const outerRing = new THREE.Mesh(
    new THREE.RingGeometry(3.38, 3.44, 64),
    new THREE.MeshBasicMaterial({ color: 0xd4a94a, side: THREE.DoubleSide, transparent: true, opacity: 0.65 })
  );
  outerRing.rotation.x = -Math.PI / 2;
  outerRing.position.y = 0.004;
  floorGroup.add(outerRing);

  const innerRing = new THREE.Mesh(
    new THREE.RingGeometry(2.25, 2.28, 64),
    new THREE.MeshBasicMaterial({ color: 0x94a3b8, side: THREE.DoubleSide, transparent: true, opacity: 0.25 })
  );
  innerRing.rotation.x = -Math.PI / 2;
  innerRing.position.y = 0.003;
  floorGroup.add(innerRing);

  const grid = new THREE.GridHelper(6.2, 16, 0x3b4454, 0x1b212c);
  grid.position.y = 0.002;
  floorGroup.add(grid);
  scene.add(floorGroup);

  const mats = makeMaterials();
  const bedrockCache = new Map();
  let currentRig = null;
  let activeRequest = 0;
  let wireframe = false;
  let combatActive = true;

  function applyWireframe(flag) {
    wireframe = flag;
    Object.values(mats).forEach((m) => {
      m.wireframe = flag;
    });
    bedrockCache.forEach((p) => {
      p.then((loaded) => {
        if (loaded?.material) {
          loaded.material.wireframe = flag;
        }
      }).catch(() => {});
    });
  }

  function disposeNode(obj) {
    obj.traverse((child) => {
      if (child.geometry) {
        child.geometry.dispose();
      }
    });
  }

  function mountFallback(id) {
    if (id === 'ah64') currentRig = buildApache(mats);
    else if (id === 'himars') currentRig = buildHimars(mats);
    else if (id === 'btr4') currentRig = buildBtr4(mats);
    else currentRig = buildAbrams(mats);
    currentRig.isProcedural = true;
    scene.add(currentRig.root);
    applyWireframe(wireframe);
  }

  function getOrLoadBedrock(id) {
    if (!bedrockCache.has(id)) {
      const asset = BEDROCK_ASSETS[id];
      const promise = loadBedrockVehicle(asset.geo, asset.tex).then((loaded) => {
        loaded.material.wireframe = wireframe;
        return loaded;
      });
      bedrockCache.set(id, promise);
    }
    return bedrockCache.get(id);
  }

  function setVehicle(id) {
    const reqId = ++activeRequest;
    if (currentRig) {
      scene.remove(currentRig.root);
      if (currentRig.isProcedural) {
        disposeNode(currentRig.root);
      }
      currentRig = null;
    }

    if (BEDROCK_ASSETS[id]) {
      getOrLoadBedrock(id)
        .then((loaded) => {
          if (reqId !== activeRequest) return;
          if (currentRig) {
            scene.remove(currentRig.root);
            if (currentRig.isProcedural) disposeNode(currentRig.root);
          }
          currentRig = attachBedrockAnimator(id, loaded);
          scene.add(currentRig.root);
          applyWireframe(wireframe);
        })
        .catch((err) => {
          console.warn(`Bedrock model fallback for ${id}:`, err);
          if (reqId === activeRequest) {
            mountFallback(id);
          }
        });
    } else {
      mountFallback(id);
    }
  }

  setVehicle(initialVehicleId);

  function resize() {
    const parent = canvas.parentElement;
    if (!parent) return;
    const w = parent.clientWidth;
    const h = parent.clientHeight;
    if (w <= 0 || h <= 0) return;
    renderer.setSize(w, h, false);
    camera.aspect = w / h;
    camera.updateProjectionMatrix();
  }

  let resizePending = 0;
  const ro = new ResizeObserver(() => {
    if (resizePending) return;
    resizePending = requestAnimationFrame(() => {
      resizePending = 0;
      resize();
    });
  });
  if (canvas.parentElement) {
    ro.observe(canvas.parentElement);
  }
  resize();

  let rafId = 0;
  let prev = performance.now();
  const start = prev;

  function animate(now) {
    rafId = requestAnimationFrame(animate);
    const dt = Math.min(0.05, (now - prev) / 1000);
    prev = now;
    const elapsed = (now - start) / 1000;

    if (currentRig) {
      currentRig.update(elapsed, dt, combatActive);
    }
    controls.update();
    renderer.render(scene, camera);
  }
  rafId = requestAnimationFrame(animate);

  return {
    setVehicle,
    setAutoRotate(enabled) {
      controls.autoRotate = enabled;
    },
    setWireframe(enabled) {
      applyWireframe(enabled);
    },
    setCombatActive(enabled) {
      combatActive = enabled;
    },
    resetCamera() {
      camera.position.set(5.4, 3.0, 5.9);
      controls.target.set(0, 0.7, 0);
      controls.update();
    },
    dispose() {
      cancelAnimationFrame(rafId);
      ro.disconnect();
      if (currentRig && currentRig.isProcedural) disposeNode(currentRig.root);
      bedrockCache.forEach((p) => {
        p.then((loaded) => {
          disposeNode(loaded.root);
          loaded.texture?.dispose();
          loaded.material?.dispose();
        }).catch(() => {});
      });
      bedrockCache.clear();
      floorGroup.traverse((c) => c.geometry && c.geometry.dispose());
      Object.values(mats).forEach((m) => m.dispose());
      envTex.dispose();
      pmrem.dispose();
      controls.dispose();
      renderer.dispose();
    }
  };
}

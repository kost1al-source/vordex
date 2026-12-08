import * as THREE from 'three';

const PIXEL_SCALE = 1 / 16;

function degToRad(deg) {
  return (deg * Math.PI) / 180;
}

/**
 * Append one quad (2 triangles) into attribute buffers.
 */
function pushQuad(positions, normals, uvs, pTL, pBL, pBR, pTR, n, u0, v0, u1, v1) {
  const verts = [pTL, pBL, pBR, pTL, pBR, pTR];
  const coords = [
    [u0, v0],
    [u0, v1],
    [u1, v1],
    [u0, v0],
    [u1, v1],
    [u1, v0]
  ];
  for (let i = 0; i < 6; i++) {
    positions.push(verts[i][0], verts[i][1], verts[i][2]);
    normals.push(n[0], n[1], n[2]);
    uvs.push(coords[i][0], coords[i][1]);
  }
}

function getBoxFaceUVs(uvOrigin, size, mirror) {
  const [u, v] = uvOrigin;
  const dx = Math.floor(size[0]);
  const dy = Math.floor(size[1]);
  const dz = Math.floor(size[2]);
  const faces = {
    east: { uv: [u, v + dz], uv_size: [dz, dy] },
    north: { uv: [u + dz, v + dz], uv_size: [dx, dy] },
    west: { uv: [u + dz + dx, v + dz], uv_size: [dz, dy] },
    south: { uv: [u + dz + dx + dz, v + dz], uv_size: [dx, dy] },
    up: { uv: [u + dz, v], uv_size: [dx, dz] },
    down: { uv: [u + dz + dx, v + dz], uv_size: [dx, -dz] }
  };
  if (mirror) {
    const tmp = faces.east;
    faces.east = faces.west;
    faces.west = tmp;
    for (const k of Object.keys(faces)) {
      const f = faces[k];
      f.uv = [f.uv[0] + f.uv_size[0], f.uv[1]];
      f.uv_size = [-f.uv_size[0], f.uv_size[1]];
    }
  }
  return faces;
}

function appendCubeFaces(positions, normals, uvs, cube, texW, texH, pivotLocal) {
  const ox = cube.origin?.[0] ?? 0;
  const oy = cube.origin?.[1] ?? 0;
  const oz = cube.origin?.[2] ?? 0;
  const sx = cube.size?.[0] ?? 0;
  const sy = cube.size?.[1] ?? 0;
  const sz = cube.size?.[2] ?? 0;
  const inf = cube.inflate ?? 0;

  // Convert Bedrock coordinates -> Three.js right-handed space (x = -x_bedrock / 16)
  // Expressed relative to parent bone pivot
  const xMin = -(ox + sx + inf) * PIXEL_SCALE - pivotLocal[0];
  const xMax = -(ox - inf) * PIXEL_SCALE - pivotLocal[0];
  const yMin = (oy - inf) * PIXEL_SCALE - pivotLocal[1];
  const yMax = (oy + sy + inf) * PIXEL_SCALE - pivotLocal[1];
  const zMin = (oz - inf) * PIXEL_SCALE - pivotLocal[2];
  const zMax = (oz + sz + inf) * PIXEL_SCALE - pivotLocal[2];

  const faceMap = Array.isArray(cube.uv)
    ? getBoxFaceUVs(cube.uv, [sx, sy, sz], Boolean(cube.mirror))
    : cube.uv || {};

  const localPos = [];
  const localNorm = [];
  const localUv = [];

  const emitFace = (faceName, pTL, pBL, pBR, pTR, norm) => {
    const fd = faceMap[faceName];
    if (!fd) return;
    const [u, v] = fd.uv || [0, 0];
    const [uw, vh] = fd.uv_size || [0, 0];
    if (uw === 0 && vh === 0) return;

    const u0 = u / texW;
    const u1 = (u + uw) / texW;
    const v0 = 1 - v / texH;
    const v1 = 1 - (v + vh) / texH;
    pushQuad(localPos, localNorm, localUv, pTL, pBL, pBR, pTR, norm, u0, v0, u1, v1);
  };

  // Bedrock face normals after X mirror:
  // north (-Z), south (+Z), east (Bedrock +X -> Three -X), west (Bedrock -X -> Three +X), up (+Y), down (-Y)
  emitFace(
    'north',
    [xMax, yMax, zMin],
    [xMax, yMin, zMin],
    [xMin, yMin, zMin],
    [xMin, yMax, zMin],
    [0, 0, -1]
  );
  emitFace(
    'south',
    [xMin, yMax, zMax],
    [xMin, yMin, zMax],
    [xMax, yMin, zMax],
    [xMax, yMax, zMax],
    [0, 0, 1]
  );
  emitFace(
    'west',
    [xMax, yMax, zMax],
    [xMax, yMin, zMax],
    [xMax, yMin, zMin],
    [xMax, yMax, zMin],
    [1, 0, 0]
  );
  emitFace(
    'east',
    [xMin, yMax, zMin],
    [xMin, yMin, zMin],
    [xMin, yMin, zMax],
    [xMin, yMax, zMax],
    [-1, 0, 0]
  );
  emitFace(
    'up',
    [xMin, yMax, zMin],
    [xMin, yMax, zMax],
    [xMax, yMax, zMax],
    [xMax, yMax, zMin],
    [0, 1, 0]
  );
  emitFace(
    'down',
    [xMin, yMin, zMax],
    [xMin, yMin, zMin],
    [xMax, yMin, zMin],
    [xMax, yMin, zMax],
    [0, -1, 0]
  );

  // If this cube has its own per-cube pivot & rotation, bake that matrix directly into vertex positions & normals
  if (cube.rotation && (cube.rotation[0] || cube.rotation[1] || cube.rotation[2])) {
    const cp = cube.pivot || [0, 0, 0];
    const cx = -cp[0] * PIXEL_SCALE - pivotLocal[0];
    const cy = cp[1] * PIXEL_SCALE - pivotLocal[1];
    const cz = cp[2] * PIXEL_SCALE - pivotLocal[2];

    const euler = new THREE.Euler(
      -degToRad(cube.rotation[0] || 0),
      -degToRad(cube.rotation[1] || 0),
      degToRad(cube.rotation[2] || 0),
      'ZYX'
    );
    const matT1 = new THREE.Matrix4().makeTranslation(cx, cy, cz);
    const matR = new THREE.Matrix4().makeRotationFromEuler(euler);
    const matT0 = new THREE.Matrix4().makeTranslation(-cx, -cy, -cz);
    const xform = matT1.multiply(matR).multiply(matT0);
    const normMat = new THREE.Matrix3().getNormalMatrix(xform);

    const vTmp = new THREE.Vector3();
    const nTmp = new THREE.Vector3();
    for (let i = 0; i < localPos.length; i += 3) {
      vTmp.set(localPos[i], localPos[i + 1], localPos[i + 2]).applyMatrix4(xform);
      nTmp.set(localNorm[i], localNorm[i + 1], localNorm[i + 2]).applyMatrix3(normMat).normalize();
      positions.push(vTmp.x, vTmp.y, vTmp.z);
      normals.push(nTmp.x, nTmp.y, nTmp.z);
    }
    uvs.push(...localUv);
  } else {
    positions.push(...localPos);
    normals.push(...localNorm);
    uvs.push(...localUv);
  }
}

/**
 * Load a Minecraft Bedrock .geo.json (format 1.12.0) + PNG texture into a Three.js hierarchy
 * preserving named articulated bones (turret, barrel, propeller, tailPropeller, etc.).
 */
export async function loadBedrockVehicle(geoUrl, textureUrl, materialOptions = {}) {
  const [geoRes, texture] = await Promise.all([
    fetch(geoUrl).then((r) => {
      if (!r.ok) throw new Error(`Failed to fetch ${geoUrl}: ${r.status}`);
      return r.json();
    }),
    new Promise((resolve, reject) => {
      const loader = new THREE.TextureLoader();
      loader.load(
        textureUrl,
        (tex) => {
          tex.colorSpace = THREE.SRGBColorSpace;
          tex.magFilter = THREE.NearestFilter;
          tex.minFilter = THREE.LinearMipmapLinearFilter;
          tex.anisotropy = 4;
          tex.needsUpdate = true;
          resolve(tex);
        },
        undefined,
        reject
      );
    })
  ]);

  const geomDef = geoRes['minecraft:geometry']?.[0];
  if (!geomDef) {
    throw new Error(`Invalid Bedrock geometry in ${geoUrl}`);
  }

  const texW = geomDef.description?.texture_width || 512;
  const texH = geomDef.description?.texture_height || 512;
  const bonesData = geomDef.bones || [];

  const material = new THREE.MeshStandardMaterial({
    map: texture,
    metalness: materialOptions.metalness ?? 0.35,
    roughness: materialOptions.roughness ?? 0.62,
    alphaTest: 0.1,
    side: THREE.DoubleSide
  });

  const rootGroup = new THREE.Group();
  const boneMap = new Map();
  const rawPivotWorld = new Map();

  for (const b of bonesData) {
    // Ignore Blockbench helper locator container if stray
    if (b.name === 'bb_main') continue;

    const grp = new THREE.Group();
    grp.name = b.name;
    const p = b.pivot || [0, 0, 0];
    const pw = [-p[0] * PIXEL_SCALE, p[1] * PIXEL_SCALE, p[2] * PIXEL_SCALE];
    rawPivotWorld.set(b.name, pw);

    if (b.rotation) {
      grp.rotation.set(
        -degToRad(b.rotation[0] || 0),
        -degToRad(b.rotation[1] || 0),
        degToRad(b.rotation[2] || 0),
        'ZYX'
      );
    }

    if (b.cubes && b.cubes.length > 0) {
      const positions = [];
      const normals = [];
      const uvs = [];
      for (const cube of b.cubes) {
        appendCubeFaces(positions, normals, uvs, cube, texW, texH, pw);
      }
      if (positions.length > 0) {
        const bg = new THREE.BufferGeometry();
        bg.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3));
        bg.setAttribute('normal', new THREE.Float32BufferAttribute(normals, 3));
        bg.setAttribute('uv', new THREE.Float32BufferAttribute(uvs, 2));
        const mesh = new THREE.Mesh(bg, material);
        mesh.castShadow = true;
        mesh.receiveShadow = true;
        grp.add(mesh);
      }
    }

    boneMap.set(b.name, { group: grp, parentName: b.parent || null, pivotWorld: pw });
  }

  for (const [, entry] of boneMap) {
    const parentEntry = entry.parentName ? boneMap.get(entry.parentName) : null;
    if (parentEntry) {
      const pp = parentEntry.pivotWorld;
      entry.group.position.set(
        entry.pivotWorld[0] - pp[0],
        entry.pivotWorld[1] - pp[1],
        entry.pivotWorld[2] - pp[2]
      );
      parentEntry.group.add(entry.group);
    } else {
      entry.group.position.set(entry.pivotWorld[0], entry.pivotWorld[1], entry.pivotWorld[2]);
      rootGroup.add(entry.group);
    }
  }

  // Normalize vehicle scale & center cleanly on the hangar turntable (max span ~5.2m, base seated at y=0)
  rootGroup.updateMatrixWorld(true);
  const box = new THREE.Box3().setFromObject(rootGroup);
  const size = new THREE.Vector3();
  const center = new THREE.Vector3();
  box.getSize(size);
  box.getCenter(center);

  const maxSpan = Math.max(size.x, size.y, size.z, 0.001);
  const targetSpan = 5.1;
  const s = targetSpan / maxSpan;

  const container = new THREE.Group();
  rootGroup.scale.setScalar(s);
  rootGroup.position.set(-center.x * s, -box.min.y * s + 0.02, -center.z * s);
  container.add(rootGroup);

  const bones = {};
  for (const [name, entry] of boneMap) {
    bones[name] = entry.group;
  }

  return {
    root: container,
    bones,
    material,
    texture
  };
}

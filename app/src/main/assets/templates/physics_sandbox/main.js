import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';
import { createPhysicsWorld } from './physics_adapter.js';

const initW = Math.max(window.innerWidth, 1);
const initH = Math.max(window.innerHeight, 1);

const renderer = new THREE.WebGLRenderer({ antialias: true, preserveDrawingBuffer: true });
renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
renderer.setSize(initW, initH);
renderer.shadowMap.enabled = true;
renderer.shadowMap.type = THREE.PCFSoftShadowMap;
renderer.toneMapping = THREE.ACESFilmicToneMapping;
renderer.toneMappingExposure = 1.12;
document.body.appendChild(renderer.domElement);

const scene = new THREE.Scene();
scene.background = new THREE.Color('#141619');
scene.fog = new THREE.Fog('#141619', 18, 48);

const pmrem = new THREE.PMREMGenerator(renderer);
scene.environment = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;

const camera = new THREE.PerspectiveCamera(46, initW / initH, 0.1, 120);
camera.position.set(7.5, 5.4, 9.2);

const controls = new OrbitControls(camera, renderer.domElement);
controls.enableDamping = true;
controls.dampingFactor = 0.06;
controls.target.set(0, 1.5, 0);
controls.maxPolarAngle = Math.PI * 0.49;

// Studio Lighting Rig
const hemiLight = new THREE.HemisphereLight(0xdce8ff, 0x26211c, 0.8);
hemiLight.name = 'Physics_HemisphereLight';
scene.add(hemiLight);

const keyLight = new THREE.DirectionalLight(0xffe8c8, 2.7);
keyLight.name = 'Physics_KeyLight';
keyLight.position.set(8, 13, 7);
keyLight.castShadow = true;
keyLight.shadow.mapSize.set(1024, 1024);
keyLight.shadow.camera.left = -11;
keyLight.shadow.camera.right = 11;
keyLight.shadow.camera.top = 11;
keyLight.shadow.camera.bottom = -11;
keyLight.shadow.camera.near = 1;
keyLight.shadow.camera.far = 34;
scene.add(keyLight);

const rimLight = new THREE.PointLight(0x5b9bd5, 18, 26);
rimLight.name = 'Physics_SteelRimLight';
rimLight.position.set(-7, 5, -6);
scene.add(rimLight);

const amberFill = new THREE.PointLight(0xe89b3c, 14, 22);
amberFill.name = 'Physics_AmberFillLight';
amberFill.position.set(6, 3.5, -5);
scene.add(amberFill);

// Procedural tiled arena floor texture
const tileCanvas = document.createElement('canvas');
tileCanvas.width = 256;
tileCanvas.height = 256;
const tctx = tileCanvas.getContext('2d');
tctx.fillStyle = '#1b1e23';
tctx.fillRect(0, 0, 256, 256);
tctx.strokeStyle = '#282e37';
tctx.lineWidth = 3;
tctx.strokeRect(0, 0, 256, 256);
tctx.strokeStyle = '#20252d';
tctx.lineWidth = 1;
tctx.beginPath();
tctx.moveTo(128, 0); tctx.lineTo(128, 256);
tctx.moveTo(0, 128); tctx.lineTo(256, 128);
tctx.stroke();
const floorTex = new THREE.CanvasTexture(tileCanvas);
floorTex.wrapS = THREE.RepeatWrapping;
floorTex.wrapT = THREE.RepeatWrapping;
floorTex.repeat.set(12, 12);

const arenaGroup = new THREE.Group();
arenaGroup.name = 'Physics_Arena_Stage';
scene.add(arenaGroup);

const arenaFloor = new THREE.Mesh(
  new THREE.BoxGeometry(16, 0.5, 16),
  new THREE.MeshStandardMaterial({ map: floorTex, roughness: 0.65, metalness: 0.18 })
);
arenaFloor.name = 'Arena_Floor';
arenaFloor.position.set(0, -0.25, 0);
arenaFloor.receiveShadow = true;
arenaGroup.add(arenaFloor);

// Low perimeter curbs to keep rolling shapes in the sandbox
const curbMat = new THREE.MeshStandardMaterial({ color: 0x2a3038, roughness: 0.45, metalness: 0.5 });
const curbs = [
  { pos: [0, 0.22, -7.85], size: [16, 0.44, 0.3] },
  { pos: [0, 0.22, 7.85], size: [16, 0.44, 0.3] },
  { pos: [-7.85, 0.22, 0], size: [0.3, 0.44, 15.4] },
  { pos: [7.85, 0.22, 0], size: [0.3, 0.44, 15.4] }
];
curbs.forEach((c, idx) => {
  const m = new THREE.Mesh(new THREE.BoxGeometry(...c.size), curbMat);
  m.name = 'Arena_Curb_' + (idx + 1);
  m.position.set(...c.pos);
  m.receiveShadow = true;
  m.castShadow = true;
  arenaGroup.add(m);
});

// Shared Reusable Studio Materials
const materials = {
  amber: new THREE.MeshStandardMaterial({ color: 0xe89b3c, roughness: 0.28, metalness: 0.72 }),
  copper: new THREE.MeshStandardMaterial({ color: 0xd97d34, roughness: 0.22, metalness: 0.88 }),
  slate: new THREE.MeshStandardMaterial({ color: 0x3b424d, roughness: 0.42, metalness: 0.65 }),
  steel: new THREE.MeshStandardMaterial({ color: 0x5b9bd5, roughness: 0.25, metalness: 0.78 }),
  ivory: new THREE.MeshStandardMaterial({ color: 0xcbd2dc, roughness: 0.52, metalness: 0.15 }),
  emerald: new THREE.MeshStandardMaterial({ color: 0x5cb874, roughness: 0.32, metalness: 0.55 })
};

const dynamicGroup = new THREE.Group();
dynamicGroup.name = 'Dynamic_Physics_Bodies';
scene.add(dynamicGroup);

const MAX_DYNAMIC_BODIES = 90;
let physics = null;
let pairs = []; // { mesh, body, userSpawned }
let activeMode = 'drop'; // 'drop' | 'fling'
let activePreset = 'pyramid';
let shapeCounter = 0;

// HUD DOM references
const hudEl = document.getElementById('physics-hud');
const engineLabelEl = document.getElementById('engine-label');
const bodyCountEl = document.getElementById('body-count');
const modeDropBtn = document.getElementById('mode-drop');
const modeFlingBtn = document.getElementById('mode-fling');
const resetBtn = document.getElementById('btn-reset');
const presetBtns = Array.from(document.querySelectorAll('[data-preset]'));

function updateHudCounts() {
  if (bodyCountEl && physics) {
    bodyCountEl.textContent = `${physics.bodyCount()} bodies`;
  }
}

function registerStaticArena() {
  physics.addStaticBox({ x: 0, y: -0.25, z: 0 }, { x: 8, y: 0.25, z: 8 });
  curbs.forEach((c) => {
    physics.addStaticBox(
      { x: c.pos[0], y: c.pos[1], z: c.pos[2] },
      { x: c.size[0] * 0.5, y: c.size[1] * 0.5, z: c.size[2] * 0.5 }
    );
  });
}

function clearDynamicObjects() {
  pairs.forEach((p) => {
    dynamicGroup.remove(p.mesh);
    if (p.mesh.geometry) p.mesh.geometry.dispose();
  });
  pairs = [];
  physics.resetWorld();
  registerStaticArena();
}

function enforceBodyCap() {
  while (pairs.length >= MAX_DYNAMIC_BODIES) {
    const idx = pairs.findIndex((p) => p.userSpawned);
    const removeIdx = idx >= 0 ? idx : 0;
    const [oldest] = pairs.splice(removeIdx, 1);
    physics.removeBody(oldest.body);
    dynamicGroup.remove(oldest.mesh);
    if (oldest.mesh.geometry) oldest.mesh.geometry.dispose();
  }
}

function spawnBox(pos, size, mat, mass = 1.0, quat = null, vel = null, angVel = null, userSpawned = false, namePrefix = 'Crate') {
  enforceBodyCap();
  const mesh = new THREE.Mesh(new THREE.BoxGeometry(size.x, size.y, size.z), mat);
  mesh.name = `${namePrefix}_${++shapeCounter}`;
  mesh.castShadow = true;
  mesh.receiveShadow = true;
  mesh.position.set(pos.x, pos.y, pos.z);
  if (quat) mesh.quaternion.copy(quat);
  dynamicGroup.add(mesh);

  const body = physics.addDynamicBox(
    pos,
    { x: size.x * 0.5, y: size.y * 0.5, z: size.z * 0.5 },
    mass,
    quat,
    vel,
    angVel
  );
  pairs.push({ mesh, body, userSpawned });
  return { mesh, body };
}

function spawnSphere(pos, radius, mat, mass = 1.6, vel = null, angVel = null, userSpawned = false, namePrefix = 'Sphere') {
  enforceBodyCap();
  const mesh = new THREE.Mesh(new THREE.SphereGeometry(radius, 28, 22), mat);
  mesh.name = `${namePrefix}_${++shapeCounter}`;
  mesh.castShadow = true;
  mesh.receiveShadow = true;
  mesh.position.set(pos.x, pos.y, pos.z);
  dynamicGroup.add(mesh);

  const body = physics.addDynamicSphere(pos, radius, mass, vel, angVel);
  pairs.push({ mesh, body, userSpawned });
  return { mesh, body };
}

function spawnCylinder(pos, radius, height, mat, mass = 1.2, quat = null, vel = null, angVel = null, userSpawned = false, namePrefix = 'Cylinder') {
  enforceBodyCap();
  const mesh = new THREE.Mesh(new THREE.CylinderGeometry(radius, radius, height, 24), mat);
  mesh.name = `${namePrefix}_${++shapeCounter}`;
  mesh.castShadow = true;
  mesh.receiveShadow = true;
  mesh.position.set(pos.x, pos.y, pos.z);
  if (quat) mesh.quaternion.copy(quat);
  dynamicGroup.add(mesh);

  const body = physics.addDynamicCylinder(pos, radius, height, mass, quat, vel, angVel);
  pairs.push({ mesh, body, userSpawned });
  return { mesh, body };
}

function spawnPolyhedron(pos, radius, mat, mass = 1.3, vel = null, angVel = null, userSpawned = false) {
  enforceBodyCap();
  const mesh = new THREE.Mesh(new THREE.IcosahedronGeometry(radius, 0), mat);
  mesh.name = `Poly_${++shapeCounter}`;
  mesh.castShadow = true;
  mesh.receiveShadow = true;
  mesh.position.set(pos.x, pos.y, pos.z);
  dynamicGroup.add(mesh);

  const body = physics.addDynamicSphere(pos, radius * 0.92, mass, vel, angVel);
  pairs.push({ mesh, body, userSpawned });
  return { mesh, body };
}

function loadPreset(presetName) {
  activePreset = presetName;
  presetBtns.forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.preset === presetName);
  });

  shapeCounter = 0;
  clearDynamicObjects();

  if (presetName === 'pyramid') {
    const layers = 5;
    const boxSize = { x: 0.92, y: 0.88, z: 0.92 };
    const gap = 0.06;
    for (let row = 0; row < layers; row++) {
      const count = layers - row;
      const y = 0.45 + row * (boxSize.y + 0.02);
      const startX = -((count - 1) * (boxSize.x + gap)) * 0.5;
      for (let col = 0; col < count; col++) {
        const mat = (row + col) % 2 === 0 ? materials.slate : materials.amber;
        spawnBox({ x: startX + col * (boxSize.x + gap), y, z: 0 }, boxSize, mat, 1.0, null, null, null, false, 'PyramidBlock');
      }
    }
    // Crown metallic sphere & flanking cylinders
    spawnSphere({ x: 0, y: 0.45 + layers * 0.9 + 0.45, z: 0 }, 0.48, materials.copper, 1.8, null, null, false, 'CrownOrb');
    spawnCylinder({ x: -3.2, y: 0.65, z: 1.8 }, 0.42, 1.25, materials.steel, 1.3, null, null, null, false, 'Pillar');
    spawnCylinder({ x: 3.2, y: 0.65, z: 1.8 }, 0.42, 1.25, materials.steel, 1.3, null, null, null, false, 'Pillar');
  } else if (presetName === 'dominoes') {
    const count = 20;
    const tileSize = { x: 0.18, y: 1.35, z: 0.72 };
    for (let i = 0; i < count; i++) {
      const t = i / (count - 1);
      const angle = -Math.PI * 0.75 + t * Math.PI * 1.45;
      const radius = 2.1 + t * 2.7;
      const x = Math.cos(angle) * radius;
      const z = Math.sin(angle) * radius;
      const q = new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(0, 1, 0), -angle + Math.PI * 0.5);
      const mat = i % 3 === 0 ? materials.amber : (i % 3 === 1 ? materials.slate : materials.steel);
      spawnBox({ x, y: 0.68, z }, tileSize, mat, 0.8, q, null, null, false, 'Domino');
    }
    // Trigger marble aimed at first domino
    const startAngle = -Math.PI * 0.75;
    const tx = Math.cos(startAngle) * 2.1;
    const tz = Math.sin(startAngle) * 2.1;
    const tangent = new THREE.Vector3(-Math.sin(startAngle), 0, Math.cos(startAngle)).normalize();
    spawnSphere(
      { x: tx - tangent.x * 1.35, y: 0.5, z: tz - tangent.z * 1.35 },
      0.42,
      materials.copper,
      2.2,
      { x: tangent.x * 6.5, y: 0, z: tangent.z * 6.5 },
      null,
      false,
      'TriggerSphere'
    );
  } else if (presetName === 'pendulum') {
    // Central 3x3x4 crate tower
    const size = { x: 0.85, y: 0.85, z: 0.85 };
    for (let yIdx = 0; yIdx < 4; yIdx++) {
      for (let xIdx = -1; xIdx <= 1; xIdx++) {
        const zOff = (yIdx % 2 === 0) ? 0 : 0.08;
        const mat = (xIdx + yIdx) % 2 === 0 ? materials.slate : materials.amber;
        spawnBox(
          { x: xIdx * 0.92, y: 0.44 + yIdx * 0.87, z: zOff },
          size,
          mat,
          0.95,
          null, null, null, false, 'TowerBlock'
        );
      }
    }
    // High-energy wrecking spheres aimed cleanly at the tower base & mid-section
    spawnSphere({ x: -5.4, y: 1.55, z: 0.1 }, 0.72, materials.copper, 5.5, { x: 13.5, y: 1.0, z: 0 }, null, false, 'WreckingBall');
    spawnSphere({ x: 5.4, y: 2.8, z: -0.2 }, 0.56, materials.steel, 3.6, { x: -11.0, y: 0.5, z: 0.2 }, null, false, 'CounterOrb');
  }

  updateHudCounts();
}

// Tap-to-Drop & Fling Raycaster (ignores drags so OrbitControls never spawns shapes)
const raycaster = new THREE.Raycaster();
const pointerNdc = new THREE.Vector2();
const groundPlane = new THREE.Plane(new THREE.Vector3(0, 1, 0), 0);
let downX = 0;
let downY = 0;
let downTs = 0;

function handleCanvasTap(clientX, clientY) {
  if (!physics) return;
  const rect = renderer.domElement.getBoundingClientRect();
  pointerNdc.x = ((clientX - rect.left) / Math.max(rect.width, 1)) * 2 - 1;
  pointerNdc.y = -((clientY - rect.top) / Math.max(rect.height, 1)) * 2 + 1;
  raycaster.setFromCamera(pointerNdc, camera);

  if (activeMode === 'fling') {
    const origin = camera.position.clone().addScaledVector(raycaster.ray.direction, 1.35);
    origin.y -= 0.15;
    const speed = 18.5;
    const vel = raycaster.ray.direction.clone().multiplyScalar(speed);
    spawnSphere(
      origin,
      0.42,
      materials.copper,
      3.0,
      { x: vel.x, y: vel.y, z: vel.z },
      { x: (Math.random() - 0.5) * 6, y: (Math.random() - 0.5) * 6, z: (Math.random() - 0.5) * 6 },
      true,
      'FlungSphere'
    );
  } else {
    const hitPoint = new THREE.Vector3();
    const hits = raycaster.intersectObjects([arenaFloor, ...dynamicGroup.children], false);
    if (hits.length > 0) {
      hitPoint.copy(hits[0].point);
    } else if (!raycaster.ray.intersectPlane(groundPlane, hitPoint)) {
      hitPoint.set(0, 0, 0);
    }
    hitPoint.x = Math.max(-6.4, Math.min(6.4, hitPoint.x));
    hitPoint.z = Math.max(-6.4, Math.min(6.4, hitPoint.z));
    const spawnPos = { x: hitPoint.x, y: Math.max(hitPoint.y + 3.0, 3.2), z: hitPoint.z };
    const angVel = { x: (Math.random() - 0.5) * 4, y: (Math.random() - 0.5) * 4, z: (Math.random() - 0.5) * 4 };
    const kind = shapeCounter % 4;
    const paletteList = [materials.amber, materials.steel, materials.copper, materials.emerald, materials.ivory];
    const mat = paletteList[shapeCounter % paletteList.length];

    if (kind === 0) {
      spawnBox(spawnPos, { x: 0.78, y: 0.78, z: 0.78 }, mat, 1.1, null, null, angVel, true, 'DropBox');
    } else if (kind === 1) {
      spawnSphere(spawnPos, 0.44, mat, 1.4, null, angVel, true, 'DropSphere');
    } else if (kind === 2) {
      spawnCylinder(spawnPos, 0.38, 0.92, mat, 1.2, null, null, angVel, true, 'DropCylinder');
    } else {
      spawnPolyhedron(spawnPos, 0.48, mat, 1.3, null, angVel, true);
    }
  }
  updateHudCounts();
}

renderer.domElement.addEventListener('pointerdown', (e) => {
  downX = e.clientX;
  downY = e.clientY;
  downTs = performance.now();
});

renderer.domElement.addEventListener('pointerup', (e) => {
  const dx = e.clientX - downX;
  const dy = e.clientY - downY;
  const dt = performance.now() - downTs;
  if (Math.hypot(dx, dy) < 10 && dt < 320) {
    handleCanvasTap(e.clientX, e.clientY);
  }
});

// Wire HUD buttons (prevent click-through onto WebGL canvas)
if (hudEl) {
  ['pointerdown', 'pointerup', 'click', 'touchstart'].forEach((evt) => {
    hudEl.addEventListener(evt, (e) => e.stopPropagation());
  });
}

if (modeDropBtn && modeFlingBtn) {
  modeDropBtn.addEventListener('click', () => {
    activeMode = 'drop';
    modeDropBtn.classList.add('active');
    modeFlingBtn.classList.remove('active');
  });
  modeFlingBtn.addEventListener('click', () => {
    activeMode = 'fling';
    modeFlingBtn.classList.add('active');
    modeDropBtn.classList.remove('active');
  });
}

presetBtns.forEach((btn) => {
  btn.addEventListener('click', () => {
    if (physics) loadPreset(btn.dataset.preset);
  });
});

if (resetBtn) {
  resetBtn.addEventListener('click', () => {
    if (physics) loadPreset(activePreset);
  });
}

window.addEventListener('resize', () => {
  const w = Math.max(window.innerWidth, 1);
  const h = Math.max(window.innerHeight, 1);
  camera.aspect = w / h;
  camera.updateProjectionMatrix();
  renderer.setSize(w, h);
});

const clock = new THREE.Clock();

async function start() {
  physics = await createPhysicsWorld(window.__THREE_STUDIO_PHYSICS_ENGINE__ || 'auto');
  if (engineLabelEl) engineLabelEl.textContent = physics.engineName;
  console.info(`Physics Collision Sandbox started offline with ${physics.engineName} (setting: ${window.__THREE_STUDIO_PHYSICS_ENGINE__ || 'auto'}).`);
  loadPreset('pyramid');

  function animate() {
    requestAnimationFrame(animate);
    const dt = Math.min(clock.getDelta(), 0.05);
    physics.step(dt);
    for (let i = 0; i < pairs.length; i++) {
      physics.syncMesh(pairs[i].body, pairs[i].mesh);
    }
    controls.update();
    renderer.render(scene, camera);
  }
  animate();
}

start().catch((err) => {
  console.error('Physics sandbox initialization failed:', err && err.message ? err.message : err);
  if (engineLabelEl) engineLabelEl.textContent = 'ERROR';
});

import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';

const initW = Math.max(window.innerWidth, 1);
const initH = Math.max(window.innerHeight, 1);

const renderer = new THREE.WebGLRenderer({ antialias: true, preserveDrawingBuffer: true });
renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
renderer.setSize(initW, initH);
renderer.shadowMap.enabled = true;
renderer.shadowMap.type = THREE.PCFSoftShadowMap;
renderer.toneMapping = THREE.ACESFilmicToneMapping;
renderer.toneMappingExposure = 1.15;
document.body.appendChild(renderer.domElement);

const scene = new THREE.Scene();
scene.background = new THREE.Color('#141619');
scene.fog = new THREE.Fog('#141619', 14, 38);

const pmrem = new THREE.PMREMGenerator(renderer);
scene.environment = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;

const camera = new THREE.PerspectiveCamera(45, initW / initH, 0.1, 120);
camera.position.set(4.8, 3.1, 5.6);

const controls = new OrbitControls(camera, renderer.domElement);
controls.enableDamping = true;
controls.dampingFactor = 0.06;
controls.target.set(0, 1.1, 0);

// Lights
const hemiLight = new THREE.HemisphereLight(0xdce8ff, 0x26211c, 0.75);
hemiLight.name = 'Studio_HemisphereLight';
scene.add(hemiLight);

const keyLight = new THREE.DirectionalLight(0xffe6c4, 2.8);
keyLight.name = 'Warm_KeyLight';
keyLight.position.set(5, 8, 5);
keyLight.castShadow = true;
keyLight.shadow.mapSize.set(1024, 1024);
keyLight.shadow.camera.near = 1;
keyLight.shadow.camera.far = 25;
scene.add(keyLight);

const rimLight = new THREE.PointLight(0x5b9bd5, 14, 18);
rimLight.name = 'SteelBlue_RimLight';
rimLight.position.set(-4.2, 3.2, -3.5);
scene.add(rimLight);

const amberAccent = new THREE.PointLight(0xe89b3c, 12, 16);
amberAccent.name = 'Amber_FillLight';
amberAccent.position.set(3.4, 1.4, -2.5);
scene.add(amberAccent);

// Procedural brushed texture for floor
const floorCanvas = document.createElement('canvas');
floorCanvas.width = 256;
floorCanvas.height = 256;
const ctx = floorCanvas.getContext('2d');
ctx.fillStyle = '#1b1e23';
ctx.fillRect(0, 0, 256, 256);
ctx.strokeStyle = '#252a32';
ctx.lineWidth = 2;
ctx.strokeRect(0, 0, 256, 256);
const floorTex = new THREE.CanvasTexture(floorCanvas);
floorTex.wrapS = THREE.RepeatWrapping;
floorTex.wrapT = THREE.RepeatWrapping;
floorTex.repeat.set(16, 16);

const floor = new THREE.Mesh(
  new THREE.CircleGeometry(14, 64),
  new THREE.MeshStandardMaterial({ map: floorTex, roughness: 0.65, metalness: 0.2 })
);
floor.name = 'Studio_Floor';
floor.rotation.x = -Math.PI / 2;
floor.receiveShadow = true;
scene.add(floor);

// Hero sculpture group
const sculptureGroup = new THREE.Group();
sculptureGroup.name = 'Hero_Sculpture_Group';
sculptureGroup.position.set(0, 1.35, 0);
scene.add(sculptureGroup);

const coreIco = new THREE.Mesh(
  new THREE.IcosahedronGeometry(0.88, 1),
  new THREE.MeshPhysicalMaterial({
    color: 0x1e2229,
    roughness: 0.16,
    metalness: 0.9,
    clearcoat: 1.0,
    clearcoatRoughness: 0.12,
    flatShading: true
  })
);
coreIco.name = 'Obsidian_Core';
coreIco.castShadow = true;
coreIco.receiveShadow = true;
sculptureGroup.add(coreIco);

const copperKnot = new THREE.Mesh(
  new THREE.TorusKnotGeometry(1.12, 0.17, 160, 28, 2, 3),
  new THREE.MeshStandardMaterial({
    color: 0xd98338,
    roughness: 0.24,
    metalness: 0.92
  })
);
copperKnot.name = 'Brushed_Copper_Knot';
copperKnot.castShadow = true;
copperKnot.receiveShadow = true;
sculptureGroup.add(copperKnot);

// Satellite PBR Material Test Spheres
const samples = [
  { name: 'Sphere_Gold_Mirror', color: 0xe8b24c, rough: 0.08, metal: 1.0, pos: [-2.6, 0.55, 1.3] },
  { name: 'Sphere_Slate_Matte', color: 0x5c6675, rough: 0.85, metal: 0.05, pos: [2.6, 0.55, 1.3] },
  { name: 'Sphere_Cobalt_Coat', color: 0x3b78b8, rough: 0.22, metal: 0.65, pos: [0, 0.55, 2.7] }
];

samples.forEach((s) => {
  const m = new THREE.Mesh(
    new THREE.SphereGeometry(0.45, 40, 40),
    new THREE.MeshStandardMaterial({ color: s.color, roughness: s.rough, metalness: s.metal })
  );
  m.name = s.name;
  m.position.set(...s.pos);
  m.castShadow = true;
  m.receiveShadow = true;
  scene.add(m);
});

console.info('PBR Material & Lighting Studio loaded offline (Three.js r' + THREE.REVISION + ')');

window.addEventListener('resize', () => {
  const w = Math.max(window.innerWidth, 1);
  const h = Math.max(window.innerHeight, 1);
  camera.aspect = w / h;
  camera.updateProjectionMatrix();
  renderer.setSize(w, h);
});

const clock = new THREE.Clock();
function animate() {
  requestAnimationFrame(animate);
  const t = clock.getElapsedTime();
  coreIco.rotation.y = t * 0.35;
  coreIco.rotation.x = Math.sin(t * 0.5) * 0.2;
  copperKnot.rotation.y = -t * 0.22;
  copperKnot.rotation.z = t * 0.14;
  controls.update();
  renderer.render(scene, camera);
}
animate();

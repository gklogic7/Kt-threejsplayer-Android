import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';

const initW = Math.max(window.innerWidth, 1);
const initH = Math.max(window.innerHeight, 1);

const renderer = new THREE.WebGLRenderer({ antialias: true, preserveDrawingBuffer: true });
renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
renderer.setSize(initW, initH);
renderer.shadowMap.enabled = true;
renderer.toneMapping = THREE.ACESFilmicToneMapping;
document.body.appendChild(renderer.domElement);

const scene = new THREE.Scene();
scene.background = new THREE.Color('#141619');
const pmrem = new THREE.PMREMGenerator(renderer);
scene.environment = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;

const camera = new THREE.PerspectiveCamera(45, initW / initH, 0.1, 100);
camera.position.set(4.8, 3.6, 5.8);

const controls = new OrbitControls(camera, renderer.domElement);
controls.enableDamping = true;
controls.target.set(0, 1.5, 0);

const keyLight = new THREE.DirectionalLight(0xfff1dc, 2.5);
keyLight.name = 'Rig_KeyLight';
keyLight.position.set(5, 7, 5);
keyLight.castShadow = true;
scene.add(keyLight);

const fillLight = new THREE.HemisphereLight(0xaad4ff, 0x22201d, 0.9);
fillLight.name = 'Rig_HemiLight';
scene.add(fillLight);

// Articulated Kinetic Gyro Rig
const rigRoot = new THREE.Group();
rigRoot.name = 'Kinetic_Gyro_Rig';
rigRoot.position.set(0, 1.65, 0);
scene.add(rigRoot);

const slateMetal = new THREE.MeshStandardMaterial({ color: 0x3b424d, roughness: 0.35, metalness: 0.82 });
const amberAlloy = new THREE.MeshStandardMaterial({ color: 0xe89b3c, roughness: 0.25, metalness: 0.88 });
const cyanAccent = new THREE.MeshStandardMaterial({ color: 0x5b9bd5, roughness: 0.2, metalness: 0.75, emissive: 0x163856, emissiveIntensity: 0.8 });

const outerRing = new THREE.Mesh(new THREE.TorusGeometry(1.55, 0.09, 20, 80), slateMetal);
outerRing.name = 'Outer_Gimbal_Ring';
outerRing.castShadow = true;
rigRoot.add(outerRing);

const midRing = new THREE.Mesh(new THREE.TorusGeometry(1.18, 0.08, 20, 72), amberAlloy);
midRing.name = 'Middle_Amber_Ring';
midRing.castShadow = true;
outerRing.add(midRing);

const innerRing = new THREE.Mesh(new THREE.TorusGeometry(0.82, 0.06, 16, 60), slateMetal);
innerRing.name = 'Inner_Stabilizer_Ring';
midRing.add(innerRing);

const coreOrb = new THREE.Mesh(new THREE.IcosahedronGeometry(0.42, 2), cyanAccent);
coreOrb.name = 'Kinetic_Core_Orb';
coreOrb.castShadow = true;
innerRing.add(coreOrb);

// Pedestal base
const pedestal = new THREE.Mesh(new THREE.CylinderGeometry(1.4, 1.7, 0.22, 48), slateMetal);
pedestal.name = 'Rig_Pedestal';
pedestal.position.set(0, 0.11, 0);
pedestal.receiveShadow = true;
scene.add(pedestal);

// Build 3 genuine Three.js Keyframe AnimationClips driven by AnimationMixer
const mixer = new THREE.AnimationMixer(rigRoot);

// Clip 1: Orbital_Gyro (6s smooth multi-axis gimbal motion)
const gyroClip = new THREE.AnimationClip('Orbital_Gyro', 6.0, [
  new THREE.NumberKeyframeTrack('Outer_Gimbal_Ring.rotation[y]', [0, 3, 6], [0, Math.PI, Math.PI * 2]),
  new THREE.NumberKeyframeTrack('Middle_Amber_Ring.rotation[x]', [0, 3, 6], [0, Math.PI * 2, Math.PI * 4]),
  new THREE.NumberKeyframeTrack('Inner_Stabilizer_Ring.rotation[z]', [0, 3, 6], [0, -Math.PI, -Math.PI * 2])
]);

// Clip 2: Pulse_Expand (4s rhythmic hover & scale pulse)
const pulseClip = new THREE.AnimationClip('Pulse_Expand', 4.0, [
  new THREE.VectorKeyframeTrack('.position', [0, 1, 2, 3, 4], [0, 1.65, 0,  0, 2.25, 0,  0, 1.65, 0,  0, 1.35, 0,  0, 1.65, 0]),
  new THREE.VectorKeyframeTrack('Kinetic_Core_Orb.scale', [0, 1, 2, 3, 4], [1, 1, 1,  1.45, 1.45, 1.45,  1, 1, 1,  0.8, 0.8, 0.8,  1, 1, 1]),
  new THREE.NumberKeyframeTrack('Middle_Amber_Ring.rotation[y]', [0, 2, 4], [0, Math.PI, Math.PI * 2])
]);

// Clip 3: Precision_Scan (5s stepped robotic inspection sweep)
const scanClip = new THREE.AnimationClip('Precision_Scan', 5.0, [
  new THREE.NumberKeyframeTrack('Outer_Gimbal_Ring.rotation[x]', [0, 1.25, 2.5, 3.75, 5.0], [0, 0.8, 0, -0.8, 0]),
  new THREE.NumberKeyframeTrack('Outer_Gimbal_Ring.rotation[z]', [0, 2.5, 5.0], [0, Math.PI, Math.PI * 2]),
  new THREE.NumberKeyframeTrack('Inner_Stabilizer_Ring.rotation[y]', [0, 2.5, 5.0], [0, Math.PI * 3, Math.PI * 6])
]);

const gyroAction = mixer.clipAction(gyroClip);
mixer.clipAction(pulseClip);
mixer.clipAction(scanClip);
gyroAction.play();

console.info('Keyframe Animation & Rig Showcase loaded with 3 AnimationClips.');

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
  mixer.update(clock.getDelta());
  controls.update();
  renderer.render(scene, camera);
}
animate();

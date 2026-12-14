import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { EffectComposer } from 'three/addons/postprocessing/EffectComposer.js';
import { RenderPass } from 'three/addons/postprocessing/RenderPass.js';
import { UnrealBloomPass } from 'three/addons/postprocessing/UnrealBloomPass.js';
import { OutputPass } from 'three/addons/postprocessing/OutputPass.js';

const initW = Math.max(window.innerWidth, 1);
const initH = Math.max(window.innerHeight, 1);

const renderer = new THREE.WebGLRenderer({ antialias: true, preserveDrawingBuffer: true });
renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
renderer.setSize(initW, initH);
renderer.toneMapping = THREE.ACESFilmicToneMapping;
renderer.toneMappingExposure = 1.05;
document.body.appendChild(renderer.domElement);

const scene = new THREE.Scene();
scene.background = new THREE.Color('#101216');

const camera = new THREE.PerspectiveCamera(48, initW / initH, 0.1, 150);
camera.position.set(0, 3.8, 7.2);

const controls = new OrbitControls(camera, renderer.domElement);
controls.enableDamping = true;
controls.target.set(0, 0.6, 0);

const composer = new EffectComposer(renderer);
composer.addPass(new RenderPass(scene, camera));
const bloomPass = new UnrealBloomPass(
  new THREE.Vector2(initW, initH),
  0.72,
  0.55,
  0.22
);
composer.addPass(bloomPass);
composer.addPass(new OutputPass());

// Custom GLSL holographic terrain ShaderMaterial
const waveUniforms = {
  uTime: { value: 0 },
  uAmberColor: { value: new THREE.Color('#e89b3c') },
  uSteelColor: { value: new THREE.Color('#4d94e0') }
};

const waveMaterial = new THREE.ShaderMaterial({
  uniforms: waveUniforms,
  wireframe: true,
  transparent: true,
  vertexShader: `
    uniform float uTime;
    varying float vElevation;
    varying vec2 vUv;
    void main() {
      vUv = uv;
      vec3 pos = position;
      float w1 = sin(pos.x * 1.15 + uTime * 1.6) * cos(pos.y * 0.95 - uTime * 1.1) * 0.65;
      float w2 = sin((pos.x + pos.y) * 2.1 - uTime * 2.2) * 0.22;
      pos.z += w1 + w2;
      vElevation = pos.z;
      gl_Position = projectionMatrix * modelViewMatrix * vec4(pos, 1.0);
    }
  `,
  fragmentShader: `
    uniform vec3 uAmberColor;
    uniform vec3 uSteelColor;
    varying float vElevation;
    varying vec2 vUv;
    void main() {
      float mixAmt = smoothstep(-0.75, 0.85, vElevation);
      vec3 col = mix(uSteelColor, uAmberColor, mixAmt);
      float edgeFade = 1.0 - smoothstep(0.32, 0.5, length(vUv - 0.5));
      gl_FragColor = vec4(col * (0.75 + mixAmt * 0.9), 0.35 + edgeFade * 0.65);
    }
  `
});

const waveMesh = new THREE.Mesh(new THREE.PlaneGeometry(10, 10, 72, 72), waveMaterial);
waveMesh.name = 'GLSL_Holo_Terrain';
waveMesh.rotation.x = -Math.PI / 2;
scene.add(waveMesh);

// Floating Fresnel Energy Crystal Shader
const crystalUniforms = {
  uTime: { value: 0 }
};

const crystalMat = new THREE.ShaderMaterial({
  uniforms: crystalUniforms,
  transparent: true,
  vertexShader: `
    varying vec3 vNormal;
    varying vec3 vViewDir;
    void main() {
      vec4 mvPos = modelViewMatrix * vec4(position, 1.0);
      vNormal = normalize(normalMatrix * normal);
      vViewDir = normalize(-mvPos.xyz);
      gl_Position = projectionMatrix * mvPos;
    }
  `,
  fragmentShader: `
    uniform float uTime;
    varying vec3 vNormal;
    varying vec3 vViewDir;
    void main() {
      float fresnel = pow(1.0 - max(dot(vNormal, vViewDir), 0.0), 2.4);
      vec3 inner = vec3(0.12, 0.22, 0.38);
      vec3 rim = vec3(0.95, 0.64, 0.24) * (1.2 + 0.35 * sin(uTime * 3.0));
      vec3 color = mix(inner, rim, fresnel);
      gl_FragColor = vec4(color, 0.88);
    }
  `
});

const crystal = new THREE.Mesh(new THREE.OctahedronGeometry(0.95, 2), crystalMat);
crystal.name = 'Fresnel_Energy_Core';
crystal.position.set(0, 1.85, 0);
scene.add(crystal);

// Starfield points
const ptsCount = 500;
const positions = new Float32Array(ptsCount * 3);
for (let i = 0; i < ptsCount; i++) {
  positions[i * 3] = (Math.random() - 0.5) * 20;
  positions[i * 3 + 1] = Math.random() * 8;
  positions[i * 3 + 2] = (Math.random() - 0.5) * 20;
}
const ptsGeo = new THREE.BufferGeometry();
ptsGeo.setAttribute('position', new THREE.BufferAttribute(positions, 3));
const particles = new THREE.Points(
  ptsGeo,
  new THREE.PointsMaterial({ color: 0xe89b3c, size: 0.06, transparent: true, opacity: 0.75 })
);
particles.name = 'Ambient_Shader_Particles';
scene.add(particles);

console.info('Custom GLSL Shader & UnrealBloomPass Lab initialized offline.');

window.addEventListener('resize', () => {
  const w = Math.max(window.innerWidth, 1);
  const h = Math.max(window.innerHeight, 1);
  camera.aspect = w / h;
  camera.updateProjectionMatrix();
  renderer.setSize(w, h);
  composer.setSize(w, h);
});

const clock = new THREE.Clock();
function animate() {
  requestAnimationFrame(animate);
  const t = clock.getElapsedTime();
  waveUniforms.uTime.value = t;
  crystalUniforms.uTime.value = t;
  crystal.rotation.y = t * 0.6;
  crystal.position.y = 1.85 + Math.sin(t * 2.0) * 0.18;
  particles.rotation.y = t * 0.04;
  controls.update();
  composer.render();
}
animate();

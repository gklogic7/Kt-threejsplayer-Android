// Offline @react-three/drei compatible helper library for Three.js Project Player
// Uses local bundled react, three, @react-three/fiber, and three/addons/* (zero CDN required).
import React, { useEffect, useMemo, useRef, useState } from 'react';
import { jsx as _jsx, jsxs as _jsxs, Fragment as _Fragment } from 'react/jsx-runtime';
import * as THREE from 'three';
import { useFrame, useThree } from '@react-three/fiber';
import { OrbitControls as ThreeOrbitControls } from 'three/addons/controls/OrbitControls.js';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { DRACOLoader } from 'three/addons/loaders/DRACOLoader.js';
import { KTX2Loader } from 'three/addons/loaders/KTX2Loader.js';
import { FBXLoader } from 'three/addons/loaders/FBXLoader.js';
import { RGBELoader } from 'three/addons/loaders/RGBELoader.js';
import { EXRLoader } from 'three/addons/loaders/EXRLoader.js';
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js';

export const OrbitControls = React.forwardRef(function OrbitControls(props, ref) {
  const {
    enableDamping = true,
    dampingFactor = 0.06,
    enableZoom = true,
    enablePan = true,
    enableRotate = true,
    autoRotate = false,
    autoRotateSpeed = 1.5,
    minDistance = 0,
    maxDistance = Infinity,
    minPolarAngle = 0,
    maxPolarAngle = Math.PI,
    target,
    makeDefault = true,
    ...rest
  } = props || {};

  const { camera, gl, set } = useThree();
  const controls = useMemo(() => new ThreeOrbitControls(camera, gl.domElement), [camera, gl]);

  useEffect(() => {
    controls.enableDamping = enableDamping;
    controls.dampingFactor = dampingFactor;
    controls.enableZoom = enableZoom;
    controls.enablePan = enablePan;
    controls.enableRotate = enableRotate;
    controls.autoRotate = autoRotate;
    controls.autoRotateSpeed = autoRotateSpeed;
    controls.minDistance = minDistance;
    controls.maxDistance = maxDistance;
    controls.minPolarAngle = minPolarAngle;
    controls.maxPolarAngle = maxPolarAngle;
    if (Array.isArray(target) && target.length === 3) {
      controls.target.set(target[0], target[1], target[2]);
    }
    controls.update();
    if (makeDefault) set({ controls });
    if (typeof ref === 'function') ref(controls);
    else if (ref) ref.current = controls;
    return () => {
      controls.dispose();
    };
  }, [controls, enableDamping, dampingFactor, enableZoom, enablePan, enableRotate, autoRotate, autoRotateSpeed, minDistance, maxDistance, minPolarAngle, maxPolarAngle, makeDefault]);

  useFrame(() => controls.update(), -1);
  return null;
});

export function Environment({ preset = 'studio', files, background = false, environmentIntensity = 1.0 }) {
  const { gl, scene } = useThree();

  useEffect(() => {
    const pmrem = new THREE.PMREMGenerator(gl);
    pmrem.compileEquirectangularShader();
    let envRT = null;
    let disposed = false;

    if (files && typeof files === 'string') {
      const isExr = files.toLowerCase().endsWith('.exr');
      const loader = isExr ? new EXRLoader() : new RGBELoader();
      loader.load(files, (tex) => {
        if (disposed) { tex.dispose(); return; }
        envRT = pmrem.fromEquirectangular(tex);
        scene.environment = envRT.texture;
        if (background) scene.background = envRT.texture;
        if ('environmentIntensity' in scene) scene.environmentIntensity = environmentIntensity;
        tex.dispose();
      });
    } else {
      envRT = pmrem.fromScene(new RoomEnvironment(), 0.04);
      scene.environment = envRT.texture;
      if (background) scene.background = envRT.texture;
      if ('environmentIntensity' in scene) scene.environmentIntensity = environmentIntensity;
    }

    return () => {
      disposed = true;
      if (envRT) envRT.dispose();
      pmrem.dispose();
    };
  }, [gl, scene, preset, files, background, environmentIntensity]);

  return null;
}

export function Float({
  children,
  speed = 1.5,
  rotationIntensity = 0.6,
  floatIntensity = 0.6,
  floatingRange = [-0.15, 0.15],
  ...props
}) {
  const groupRef = useRef();
  const offset = useRef(Math.random() * 100);

  useFrame((state) => {
    if (!groupRef.current) return;
    const t = offset.current + state.clock.getElapsedTime();
    groupRef.current.rotation.x = (Math.cos((t / 4) * speed) / 8) * rotationIntensity;
    groupRef.current.rotation.y = (Math.sin((t / 4) * speed) / 8) * rotationIntensity;
    groupRef.current.rotation.z = (Math.sin((t / 4) * speed) / 20) * rotationIntensity;
    const yPos = Math.sin((t / 2) * speed) * 0.5 + 0.5;
    const [minY, maxY] = floatingRange;
    groupRef.current.position.y = (minY + yPos * (maxY - minY)) * floatIntensity;
  });

  return _jsx('group', { ref: groupRef, ...props, children });
}

export function Sparkles({ count = 60, scale = 5, size = 0.06, speed = 0.4, color = '#e89b3c', opacity = 0.85, ...props }) {
  const ptsRef = useRef();
  const s = Array.isArray(scale) ? scale : [scale, scale, scale];
  const positions = useMemo(() => {
    const arr = new Float32Array(count * 3);
    for (let i = 0; i < count; i++) {
      arr[i * 3] = (Math.random() - 0.5) * s[0];
      arr[i * 3 + 1] = (Math.random() - 0.5) * s[1];
      arr[i * 3 + 2] = (Math.random() - 0.5) * s[2];
    }
    return arr;
  }, [count, s[0], s[1], s[2]]);

  useFrame((_, delta) => {
    if (ptsRef.current) {
      ptsRef.current.rotation.y += delta * speed * 0.2;
    }
  });

  return _jsxs('points', {
    ref: ptsRef,
    name: 'Drei_Sparkles',
    ...props,
    children: [
      _jsx('bufferGeometry', {
        children: _jsx('bufferAttribute', {
          attach: 'attributes-position',
          count,
          array: positions,
          itemSize: 3
        })
      }),
      _jsx('pointsMaterial', { color, size, transparent: true, opacity, sizeAttenuation: true })
    ]
  });
}

export function Stars({ radius = 40, depth = 30, count = 800, factor = 0.25, speed = 0.3 }) {
  const ref = useRef();
  const positions = useMemo(() => {
    const arr = new Float32Array(count * 3);
    for (let i = 0; i < count; i++) {
      const r = radius + Math.random() * depth;
      const theta = Math.acos(2 * Math.random() - 1);
      const phi = Math.random() * Math.PI * 2;
      arr[i * 3] = r * Math.sin(theta) * Math.cos(phi);
      arr[i * 3 + 1] = r * Math.sin(theta) * Math.sin(phi);
      arr[i * 3 + 2] = r * Math.cos(theta);
    }
    return arr;
  }, [radius, depth, count]);

  useFrame((_, dt) => {
    if (ref.current) ref.current.rotation.y += dt * speed * 0.05;
  });

  return _jsxs('points', {
    ref,
    name: 'Drei_Stars',
    children: [
      _jsx('bufferGeometry', {
        children: _jsx('bufferAttribute', {
          attach: 'attributes-position',
          count,
          array: positions,
          itemSize: 3
        })
      }),
      _jsx('pointsMaterial', { color: '#dce8ff', size: factor, transparent: true, opacity: 0.75 })
    ]
  });
}

export function ContactShadows({ position = [0, 0.005, 0], opacity = 0.45, scale = 10, color = '#000000' }) {
  return _jsxs('mesh', {
    name: 'Drei_ContactShadows',
    position,
    rotation: [-Math.PI / 2, 0, 0],
    receiveShadow: true,
    children: [
      _jsx('circleGeometry', { args: [scale * 0.5, 48] }),
      _jsx('shadowMaterial', { color, opacity, transparent: true })
    ]
  });
}

export function Grid({ args = [16, 16], cellColor = '#2d323b', sectionColor = '#5b9bd5', ...props }) {
  return _jsx('gridHelper', { args: [args[0], args[1], sectionColor, cellColor], ...props });
}

export function Center({ children, ...props }) {
  const outer = useRef();
  const inner = useRef();
  useEffect(() => {
    if (!inner.current) return;
    const box = new THREE.Box3().setFromObject(inner.current);
    if (!box.isEmpty()) {
      const center = box.getCenter(new THREE.Vector3());
      inner.current.position.sub(center);
    }
  }, [children]);
  return _jsx('group', { ref: outer, ...props, children: _jsx('group', { ref: inner, children }) });
}

export function RoundedBox({ args = [1, 1, 1], radius = 0.08, smoothness = 4, children, ...props }) {
  const geo = useMemo(() => new RoundedBoxGeometry(args[0], args[1], args[2], smoothness, radius), [args[0], args[1], args[2], smoothness, radius]);
  useEffect(() => () => geo.dispose(), [geo]);
  return _jsx('mesh', { geometry: geo, ...props, children });
}

export function PerspectiveCamera({ makeDefault = false, fov = 45, near = 0.1, far = 500, position = [0, 2, 5], ...props }) {
  const camRef = useRef();
  const { set, size } = useThree();
  useEffect(() => {
    if (camRef.current) {
      camRef.current.aspect = size.width / Math.max(size.height, 1);
      camRef.current.updateProjectionMatrix();
      if (makeDefault) set({ camera: camRef.current });
    }
  }, [makeDefault, size.width, size.height, set]);
  return _jsx('perspectiveCamera', { ref: camRef, fov, near, far, position, ...props });
}

export function Stage({ children, intensity = 1.0, environment = 'studio' }) {
  return _jsxs(_Fragment, {
    children: [
      _jsx('ambientLight', { intensity: 0.4 * intensity }),
      _jsx('directionalLight', { position: [5, 8, 5], intensity: 2.0 * intensity, castShadow: true }),
      _jsx(Environment, { preset: environment }),
      _jsx(Center, { children })
    ]
  });
}

export function Html() {
  return null;
}

const gltfCache = new Map();
export function useGLTF(url) {
  const { gl } = useThree();
  const [data, setData] = useState(() => gltfCache.get(url) || { scene: new THREE.Group(), nodes: {}, materials: {}, animations: [] });

  useEffect(() => {
    if (!url) return;
    if (gltfCache.has(url)) { setData(gltfCache.get(url)); return; }
    const loader = new GLTFLoader();
    const libsBase = window.__THREE_STUDIO_LIBS_BASE__ || 'https://project.threejsplayer.local/__studio_libs__';
    const draco = new DRACOLoader();
    draco.setDecoderPath(`${libsBase}/active/addons/libs/draco/gltf/`);
    loader.setDRACOLoader(draco);
    const ktx2 = new KTX2Loader();
    ktx2.setTranscoderPath(`${libsBase}/active/addons/libs/basis/`);
    ktx2.detectSupport(gl);
    loader.setKTX2Loader(ktx2);
    loader.load(url, (gltf) => {
      const nodes = {};
      const materials = {};
      gltf.scene.traverse((obj) => {
        if (obj.name) nodes[obj.name] = obj;
        if (obj.material && obj.material.name) materials[obj.material.name] = obj.material;
      });
      const result = { ...gltf, nodes, materials };
      gltfCache.set(url, result);
      setData(result);
    });
  }, [url, gl]);

  return data;
}
useGLTF.preload = () => {};

export function useFBX(url) {
  const [group, setGroup] = useState(() => new THREE.Group());
  useEffect(() => {
    if (!url) return;
    new FBXLoader().load(url, (obj) => setGroup(obj));
  }, [url]);
  return group;
}

export function useTexture(input) {
  const urls = Array.isArray(input) ? input : [input];
  const textures = useMemo(() => {
    const loader = new THREE.TextureLoader();
    return urls.map((u) => (u ? loader.load(u) : new THREE.Texture()));
  }, [urls.join('|')]);
  return Array.isArray(input) ? textures : textures[0];
}

export function useAnimations(clips, root) {
  const mixer = useMemo(() => new THREE.AnimationMixer(root?.current || new THREE.Object3D()), [root?.current]);
  const actions = useMemo(() => {
    const map = {};
    if (Array.isArray(clips)) {
      clips.forEach((c) => { map[c.name] = mixer.clipAction(c, root?.current); });
    }
    return map;
  }, [clips, mixer, root?.current]);

  useFrame((_, delta) => mixer.update(delta));
  return { ref: root, clips, mixer, actions, names: Object.keys(actions) };
}

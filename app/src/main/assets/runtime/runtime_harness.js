// Three.js Project Player — Sandboxed Offline Runtime Instrumentation Harness
// Automatically attaches to any Three.js project via ES module singleton prototypes.
import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { TransformControls } from 'three/addons/controls/TransformControls.js';
import { GLTFExporter } from 'three/addons/exporters/GLTFExporter.js';
import { RGBELoader } from 'three/addons/loaders/RGBELoader.js';
import { EXRLoader } from 'three/addons/loaders/EXRLoader.js';

(function initStudioHarness() {
  if (window.__THREE_STUDIO_HARNESS_ACTIVE__) return;
  window.__THREE_STUDIO_HARNESS_ACTIVE__ = true;

  const STUDIO_TAG = '__three_studio_internal__';

  const state = {
    renderer: null,
    scene: null,
    camera: null,
    orthoCamera: null,
    activeCameraMode: 'PERSPECTIVE', // PERSPECTIVE | ORTHOGRAPHIC
    shadingMode: 'MATERIAL', // MATERIAL | SOLID | WIREFRAME | LIGHTING
    viewportLayout: 'SINGLE', // SINGLE | DUAL_WIREFRAME | DUAL_COMPARE
    splitRatio: 0.5,
    transformTool: 'SELECT', // SELECT | MOVE | Rotate | Scale
    navigationMode: 'HYBRID', // STUDIO_ORBIT | PROJECT_NATIVE | HYBRID
    paused: false,
    showGrid: true,
    showAxes: true,
    selectedUuid: null,
    gridHelper: null,
    axesHelper: null,
    selectionBox: null,
    transformControls: null,
    studioOrbit: null,
    projectOrbit: null,
    cameraSnapAnim: null,
    lastSentQuat: null,
    lastOrientationTs: 0,
    tmpQuat: new THREE.Quaternion(),
    solidOverrideMat: new THREE.MeshStandardMaterial({ color: 0x9aa2ad, roughness: 0.72, metalness: 0.08 }),
    wireOverrideMat: new THREE.MeshBasicMaterial({ color: 0xe89b3c, wireframe: true }),
    lightingOverrideMat: new THREE.MeshLambertMaterial({ color: 0xdddddd }),
    originalSnapshots: new Map(), // uuid -> saved original props
    modifiedUuids: new Set(),
    mixers: new Set(),
    actions: new Map(), // clipName -> { mixer, action, clip }
    activeClipName: null,
    animPaused: false,
    animLoop: true,
    animSpeed: 1.0,
    fpsLimit: 60,
    resolutionScale: 1.0,
    shadowQuality: 1,
    lastFrameTs: 0,
    frameCount: 0,
    fpsAccumTs: performance.now(),
    currentFps: 60,
    lastTelemetryTs: 0,
    lastHierarchyTs: 0,
    hierarchyDirty: true,
    gpuInfoSent: false,
    pointerDownPos: null,
    pointerDownTime: 0,
    lastTapTime: 0,
    longPressTimer: null,
    raycaster: new THREE.Raycaster(),
    textureLoader: new THREE.TextureLoader(),
    pmremGenerator: null,
    renderInProgress: false,
  };

  function postToNative(type, payload) {
    try {
      if (window.__ThreeStudioNative__ && typeof window.__ThreeStudioNative__.postMessage === 'function') {
        window.__ThreeStudioNative__.postMessage(JSON.stringify({ type, payload }));
      }
    } catch (_) {
      // Bridge unavailable
    }
  }

  function isStudioInternal(obj) {
    let curr = obj;
    while (curr) {
      if (curr.userData && curr.userData[STUDIO_TAG]) return true;
      curr = curr.parent;
    }
    return false;
  }

  function markInternal(obj) {
    obj.userData = obj.userData || {};
    obj.userData[STUDIO_TAG] = true;
    obj.traverse((child) => {
      child.userData = child.userData || {};
      child.userData[STUDIO_TAG] = true;
    });
    return obj;
  }

  function captureOriginalIfNeeded(obj) {
    if (!obj || state.originalSnapshots.has(obj.uuid)) return;
    const snap = {
      name: obj.name,
      visible: obj.visible,
      castShadow: obj.castShadow,
      receiveShadow: obj.receiveShadow,
      renderOrder: obj.renderOrder,
      frustumCulled: obj.frustumCulled,
      layersMask: obj.layers.mask,
      position: obj.position.clone(),
      rotation: obj.rotation.clone(),
      scale: obj.scale.clone(),
    };
    if (obj.material && !Array.isArray(obj.material)) {
      const m = obj.material;
      snap.material = {
        color: m.color ? m.color.getHex() : null,
        roughness: typeof m.roughness === 'number' ? m.roughness : null,
        metalness: typeof m.metalness === 'number' ? m.metalness : null,
        opacity: typeof m.opacity === 'number' ? m.opacity : null,
        transparent: typeof m.transparent === 'boolean' ? m.transparent : null,
        emissive: m.emissive ? m.emissive.getHex() : null,
        emissiveIntensity: typeof m.emissiveIntensity === 'number' ? m.emissiveIntensity : null,
        wireframe: typeof m.wireframe === 'boolean' ? m.wireframe : null,
      };
    }
    if (obj.isLight) {
      snap.light = {
        color: obj.color ? obj.color.getHex() : null,
        intensity: obj.intensity,
      };
    }
    state.originalSnapshots.set(obj.uuid, snap);
  }

  function applyOriginalStateTemporarily(applyOrig) {
    const savedCurrent = new Map();
    if (!state.scene) return savedCurrent;
    if (applyOrig) {
      for (const [uuid, orig] of state.originalSnapshots.entries()) {
        const obj = state.scene.getObjectByProperty('uuid', uuid);
        if (!obj) continue;
        savedCurrent.set(uuid, {
          visible: obj.visible,
          position: obj.position.clone(),
          rotation: obj.rotation.clone(),
          scale: obj.scale.clone(),
          color: obj.material && obj.material.color ? obj.material.color.getHex() : null,
          roughness: obj.material && typeof obj.material.roughness === 'number' ? obj.material.roughness : null,
          metalness: obj.material && typeof obj.material.metalness === 'number' ? obj.material.metalness : null,
          wireframe: obj.material && typeof obj.material.wireframe === 'boolean' ? obj.material.wireframe : null,
        });
        obj.visible = orig.visible;
        obj.position.copy(orig.position);
        obj.rotation.copy(orig.rotation);
        obj.scale.copy(orig.scale);
        if (orig.material && obj.material && !Array.isArray(obj.material)) {
          if (orig.material.color !== null && obj.material.color) obj.material.color.setHex(orig.material.color);
          if (orig.material.roughness !== null) obj.material.roughness = orig.material.roughness;
          if (orig.material.metalness !== null) obj.material.metalness = orig.material.metalness;
          if (orig.material.wireframe !== null) obj.material.wireframe = orig.material.wireframe;
        }
      }
    }
    return savedCurrent;
  }

  function restoreFromTemp(savedCurrent) {
    if (!state.scene) return;
    for (const [uuid, cur] of savedCurrent.entries()) {
      const obj = state.scene.getObjectByProperty('uuid', uuid);
      if (!obj) continue;
      obj.visible = cur.visible;
      obj.position.copy(cur.position);
      obj.rotation.copy(cur.rotation);
      obj.scale.copy(cur.scale);
      if (obj.material && !Array.isArray(obj.material)) {
        if (cur.color !== null && obj.material.color) obj.material.color.setHex(cur.color);
        if (cur.roughness !== null) obj.material.roughness = cur.roughness;
        if (cur.metalness !== null) obj.material.metalness = cur.metalness;
        if (cur.wireframe !== null) obj.material.wireframe = cur.wireframe;
      }
    }
  }

  function ensureStudioHelpers(scene, camera, renderer) {
    if (!state.gridHelper) {
      const grid = new THREE.GridHelper(20, 20, 0x5b9bd5, 0x2d323b);
      grid.name = '__StudioGrid';
      grid.visible = state.showGrid;
      markInternal(grid);
      state.gridHelper = grid;
      scene.add(grid);
    } else if (state.gridHelper.parent !== scene) {
      scene.add(state.gridHelper);
    }
    state.gridHelper.visible = state.showGrid;

    if (!state.axesHelper) {
      const axes = new THREE.AxesHelper(2.5);
      axes.name = '__StudioAxes';
      axes.visible = state.showAxes;
      markInternal(axes);
      state.axesHelper = axes;
      scene.add(axes);
    } else if (state.axesHelper.parent !== scene) {
      scene.add(state.axesHelper);
    }
    state.axesHelper.visible = state.showAxes;

    if (!state.transformControls && renderer && renderer.domElement && camera) {
      try {
        const tc = new TransformControls(camera, renderer.domElement);
        const helper = tc.getHelper ? tc.getHelper() : tc;
        markInternal(helper);
        if (helper !== tc) tc.userData = { [STUDIO_TAG]: true };
        tc.visible = false;
        tc.enabled = false;
        tc.addEventListener('objectChange', () => {
          if (tc.object) {
            state.modifiedUuids.add(tc.object.uuid);
            sendSelectedObjectDetails(tc.object);
          }
        });
        tc.addEventListener('dragging-changed', (ev) => {
          if (state.studioOrbit) state.studioOrbit.enabled = !ev.value && state.navigationMode === 'STUDIO_ORBIT';
        });
        scene.add(helper);
        state.transformControls = tc;
      } catch (_) {}
    }

    if (!state.studioOrbit && renderer && renderer.domElement && camera) {
      try {
        const orbit = new OrbitControls(camera, renderer.domElement);
        orbit.enableDamping = true;
        orbit.dampingFactor = 0.08;
        orbit.enabled = state.navigationMode === 'STUDIO_ORBIT';
        state.studioOrbit = orbit;
      } catch (_) {}
    }
  }

  function setupCanvasInteractions(renderer) {
    const dom = renderer.domElement;
    if (!dom || dom.__studioListenersAttached__) return;
    dom.__studioListenersAttached__ = true;

    // Ensure 0x0 initial layout or Compose pane resize always triggers a clean WebGL resize
    if (typeof ResizeObserver !== 'undefined') {
      try {
        let lastW = window.innerWidth;
        let lastH = window.innerHeight;
        const ro = new ResizeObserver(() => {
          const w = window.innerWidth;
          const h = window.innerHeight;
          if (w > 0 && h > 0 && (w !== lastW || h !== lastH)) {
            lastW = w;
            lastH = h;
            window.dispatchEvent(new Event('resize'));
          }
        });
        ro.observe(document.documentElement);
      } catch (_) {}
    }

    dom.addEventListener('webglcontextlost', (e) => {
      e.preventDefault();
      postToNative('context_lost', { message: 'WebGL context lost due to GPU memory pressure.' });
    }, false);

    dom.addEventListener('webglcontextrestored', () => {
      postToNative('context_restored', { message: 'WebGL context restored cleanly.' });
    }, false);

    dom.addEventListener('pointerdown', (e) => {
      state.cameraSnapAnim = null;
      if (e.button === 2) {
        postToNative('context_menu', { x: e.clientX, y: e.clientY, selectedUuid: state.selectedUuid });
        return;
      }
      state.pointerDownPos = { x: e.clientX, y: e.clientY };
      state.pointerDownTime = performance.now();
      clearTimeout(state.longPressTimer);
      state.longPressTimer = setTimeout(() => {
        if (state.pointerDownPos) {
          postToNative('context_menu', { x: e.clientX, y: e.clientY, selectedUuid: state.selectedUuid });
        }
      }, 650);
    }, { passive: true });

    dom.addEventListener('pointermove', (e) => {
      if (!state.pointerDownPos) return;
      const dx = e.clientX - state.pointerDownPos.x;
      const dy = e.clientY - state.pointerDownPos.y;
      if (Math.hypot(dx, dy) > 10) {
        clearTimeout(state.longPressTimer);
      }
    }, { passive: true });

    dom.addEventListener('pointerup', (e) => {
      clearTimeout(state.longPressTimer);
      if (!state.pointerDownPos) return;
      const dx = e.clientX - state.pointerDownPos.x;
      const dy = e.clientY - state.pointerDownPos.y;
      const dt = performance.now() - state.pointerDownTime;
      state.pointerDownPos = null;
      if (Math.hypot(dx, dy) < 10 && dt < 320 && state.navigationMode !== 'PROJECT_NATIVE') {
        const now = performance.now();
        const isDoubleTap = (now - state.lastTapTime) < 320;
        state.lastTapTime = now;
        pickObjectAt(e.clientX, e.clientY, dom, isDoubleTap);
      }
    }, { passive: true });

    dom.addEventListener('contextmenu', (e) => {
      e.preventDefault();
      postToNative('context_menu', { x: e.clientX, y: e.clientY, selectedUuid: state.selectedUuid });
    });
  }

  function pickObjectAt(clientX, clientY, dom, focusAfter) {
    if (!state.scene || !state.camera) return;
    const rect = dom.getBoundingClientRect();
    const ndc = new THREE.Vector2(
      ((clientX - rect.left) / rect.width) * 2 - 1,
      -((clientY - rect.top) / rect.height) * 2 + 1
    );
    const activeCam = getActiveCamera();
    state.raycaster.setFromCamera(ndc, activeCam);
    const candidates = [];
    state.scene.traverse((obj) => {
      if (!isStudioInternal(obj) && obj.visible && (obj.isMesh || obj.isSprite || obj.isPoints || obj.isLine)) {
        candidates.push(obj);
      }
    });
    const hits = state.raycaster.intersectObjects(candidates, false);
    if (hits.length > 0) {
      selectObjectByUuid(hits[0].object.uuid);
      if (focusAfter) focusOnObject(hits[0].object);
    }
  }

  function focusOnObject(obj) {
    if (!obj || !state.camera) return;
    const box = new THREE.Box3().setFromObject(obj);
    const center = box.isEmpty() ? obj.position.clone() : box.getCenter(new THREE.Vector3());
    const size = box.isEmpty() ? new THREE.Vector3(2, 2, 2) : box.getSize(new THREE.Vector3());
    const maxDim = Math.max(size.x, size.y, size.z, 0.5);
    const dist = maxDim * 2.2;
    const dir = state.camera.position.clone().sub(center).normalize();
    if (dir.lengthSq() < 0.001) dir.set(1, 0.7, 1).normalize();
    state.camera.position.copy(center).addScaledVector(dir, dist);
    state.camera.lookAt(center);
    if (state.studioOrbit) {
      state.studioOrbit.target.copy(center);
      state.studioOrbit.update();
    }
  }

  function getActiveOrbitTarget() {
    if (state.projectOrbit && state.projectOrbit.target) {
      return state.projectOrbit.target.clone();
    }
    if (state.studioOrbit && state.studioOrbit.target) {
      return state.studioOrbit.target.clone();
    }
    return new THREE.Vector3(0, 0.5, 0);
  }

  function applyOrbitCameraPosition(pos, target) {
    if (!state.camera) return;
    state.camera.position.copy(pos);
    state.camera.up.set(0, 1, 0);
    state.camera.lookAt(target);
    if (state.studioOrbit) {
      state.studioOrbit.target.copy(target);
    }
    if (state.projectOrbit && state.projectOrbit.target) {
      state.projectOrbit.target.copy(target);
    }
    if (state.orthoCamera) {
      state.orthoCamera.position.copy(state.camera.position);
      state.orthoCamera.quaternion.copy(state.camera.quaternion);
    }
  }

  function emitCameraOrientation(cam, now, force) {
    if (!cam) return;
    if (!force && now - state.lastOrientationTs < 32) return;
    cam.getWorldQuaternion(state.tmpQuat);
    const q = state.tmpQuat;
    if (!force && state.lastSentQuat) {
      const dot = Math.abs(
        q.x * state.lastSentQuat.x +
        q.y * state.lastSentQuat.y +
        q.z * state.lastSentQuat.z +
        q.w * state.lastSentQuat.w
      );
      if (dot > 0.99992) return;
    }
    state.lastSentQuat = { x: q.x, y: q.y, z: q.z, w: q.w };
    state.lastOrientationTs = now;
    postToNative('camera_orientation', {
      qx: Number(q.x.toFixed(5)),
      qy: Number(q.y.toFixed(5)),
      qz: Number(q.z.toFixed(5)),
      qw: Number(q.w.toFixed(5)),
    });
  }

  function stepCameraSnapAnim(now) {
    const anim = state.cameraSnapAnim;
    if (!anim || !state.camera) return false;
    const rawT = Math.min(1, (now - anim.startTime) / anim.duration);
    // Smooth ease-out cubic
    const t = 1 - Math.pow(1 - rawT, 3);
    const dir = new THREE.Vector3().lerpVectors(anim.startDir, anim.endDir, t);
    if (dir.lengthSq() < 1e-6) {
      // Opposite 180° flip: route smoothly through an orthogonal midpoint so camera never collapses onto target
      const upRef = Math.abs(anim.startDir.y) > 0.9 ? new THREE.Vector3(1, 0, 0) : new THREE.Vector3(0, 1, 0);
      const mid = new THREE.Vector3().crossVectors(anim.startDir, upRef).normalize();
      const s1 = anim.startDir.clone().lerp(mid, Math.min(1, t * 2));
      const s2 = mid.clone().lerp(anim.endDir, Math.max(0, (t - 0.5) * 2));
      dir.copy(t < 0.5 ? s1 : s2).normalize();
    } else {
      dir.normalize();
    }
    const dist = anim.startDist + (anim.endDist - anim.startDist) * t;
    const target = new THREE.Vector3().lerpVectors(anim.startTarget, anim.endTarget, t);
    const nextPos = target.clone().addScaledVector(dir, dist);
    applyOrbitCameraPosition(nextPos, target);
    if (rawT >= 1) {
      state.cameraSnapAnim = null;
      emitCameraOrientation(getActiveCamera(), now, true);
    }
    return true;
  }

  function startCameraSnap(directionVec, overrideTarget, overrideDist) {
    if (!state.camera) return;
    const startTarget = getActiveOrbitTarget();
    const endTarget = overrideTarget ? overrideTarget.clone() : startTarget.clone();
    const offset = state.camera.position.clone().sub(startTarget);
    const currentDist = offset.length();
    const startDist = currentDist > 0.05 ? currentDist : 6.0;
    const endDist = typeof overrideDist === 'number' ? overrideDist : Math.min(48, Math.max(1.8, startDist));
    const startDir = currentDist > 0.05 ? offset.normalize() : new THREE.Vector3(0, 0, 1);
    const endDir = directionVec.clone().normalize();
    state.cameraSnapAnim = {
      startTime: performance.now(),
      duration: 240,
      startTarget,
      endTarget,
      startDist,
      endDist,
      startDir,
      endDir,
    };
    const drive = () => {
      if (!state.cameraSnapAnim) return;
      const now = performance.now();
      stepCameraSnapAnim(now);
      if (state.paused && state.renderer && state.scene && state.camera) {
        origRender.call(state.renderer, state.scene, getActiveCamera());
        emitCameraOrientation(getActiveCamera(), now, false);
      }
      if (state.cameraSnapAnim) requestAnimationFrame(drive);
    };
    requestAnimationFrame(drive);
  }

  function getActiveCamera() {
    if (state.activeCameraMode === 'ORTHOGRAPHIC' && state.camera && state.renderer) {
      const size = new THREE.Vector2();
      state.renderer.getSize(size);
      const aspect = size.x / Math.max(size.y, 1);
      const target = getActiveOrbitTarget();
      const dist = state.camera.position.distanceTo(target);
      const frustum = Math.max(1.2, dist * 0.48);
      if (!state.orthoCamera) {
        state.orthoCamera = new THREE.OrthographicCamera(
          -frustum * aspect, frustum * aspect, frustum, -frustum, 0.01, 2000
        );
      } else {
        state.orthoCamera.left = -frustum * aspect;
        state.orthoCamera.right = frustum * aspect;
        state.orthoCamera.top = frustum;
        state.orthoCamera.bottom = -frustum;
        state.orthoCamera.updateProjectionMatrix();
      }
      state.orthoCamera.position.copy(state.camera.position);
      state.orthoCamera.quaternion.copy(state.camera.quaternion);
      return state.orthoCamera;
    }
    return state.camera;
  }

  function serializeHierarchy() {
    if (!state.scene) return [];
    const nodes = [];
    function walk(obj, depth, parentUuid) {
      if (isStudioInternal(obj)) return;
      const type = obj.isSkinnedMesh ? 'SkinnedMesh'
        : obj.isInstancedMesh ? 'InstancedMesh'
        : obj.isMesh ? 'Mesh'
        : obj.isLight ? obj.type
        : obj.isCamera ? obj.type
        : obj.isSprite ? 'Sprite'
        : obj.isPoints ? 'Points'
        : obj.isLine ? 'Line'
        : obj.isAudio ? 'Audio'
        : obj.type || 'Object3D';
      nodes.push({
        uuid: obj.uuid,
        name: obj.name || `${type}_${obj.id}`,
        type,
        depth,
        parentUuid: parentUuid || '',
        visible: obj.visible,
        childCount: obj.children.filter((c) => !isStudioInternal(c)).length,
        modified: state.modifiedUuids.has(obj.uuid),
      });
      for (const child of obj.children) {
        walk(child, depth + 1, obj.uuid);
      }
    }
    walk(state.scene, 0, '');
    return nodes;
  }

  function serializeObjectDetails(obj) {
    if (!obj) return null;
    const radToDeg = 180 / Math.PI;
    const detail = {
      uuid: obj.uuid,
      name: obj.name || `${obj.type}_${obj.id}`,
      type: obj.type,
      visible: obj.visible,
      castShadow: !!obj.castShadow,
      receiveShadow: !!obj.receiveShadow,
      renderOrder: obj.renderOrder || 0,
      frustumCulled: !!obj.frustumCulled,
      layersMask: obj.layers.mask,
      modified: state.modifiedUuids.has(obj.uuid),
      position: [obj.position.x, obj.position.y, obj.position.z],
      rotation: [obj.rotation.x * radToDeg, obj.rotation.y * radToDeg, obj.rotation.z * radToDeg],
      scale: [obj.scale.x, obj.scale.y, obj.scale.z],
      material: null,
      light: null,
    };

    const mat = Array.isArray(obj.material) ? obj.material[0] : obj.material;
    if (mat) {
      detail.material = {
        uuid: mat.uuid,
        name: mat.name || mat.type,
        type: mat.type,
        color: mat.color ? '#' + mat.color.getHexString() : '#ffffff',
        roughness: typeof mat.roughness === 'number' ? mat.roughness : 0.5,
        metalness: typeof mat.metalness === 'number' ? mat.metalness : 0.0,
        opacity: typeof mat.opacity === 'number' ? mat.opacity : 1.0,
        transparent: !!mat.transparent,
        emissive: mat.emissive ? '#' + mat.emissive.getHexString() : '#000000',
        emissiveIntensity: typeof mat.emissiveIntensity === 'number' ? mat.emissiveIntensity : 1.0,
        wireframe: !!mat.wireframe,
        hasMap: !!mat.map,
        hasNormalMap: !!mat.normalMap,
        hasAoMap: !!mat.aoMap,
        hasBumpMap: !!mat.bumpMap,
        hasDisplacementMap: !!mat.displacementMap,
        hasEnvMap: !!mat.envMap,
      };
    }

    if (obj.isLight) {
      detail.light = {
        type: obj.type,
        color: obj.color ? '#' + obj.color.getHexString() : '#ffffff',
        intensity: typeof obj.intensity === 'number' ? obj.intensity : 1.0,
        castShadow: !!obj.castShadow,
        shadowMapSize: obj.shadow && obj.shadow.mapSize ? obj.shadow.mapSize.width : 1024,
      };
    }
    return detail;
  }

  function serializeEnvironment() {
    if (!state.scene) return null;
    const bg = state.scene.background && state.scene.background.isColor
      ? '#' + state.scene.background.getHexString() : '#141619';
    let fogType = 'NONE';
    let fogColor = '#141619';
    let fogNear = 5;
    let fogFar = 40;
    let fogDensity = 0.03;
    if (state.scene.fog) {
      fogColor = '#' + state.scene.fog.color.getHexString();
      if (state.scene.fog.isFogExp2) {
        fogType = 'EXP2';
        fogDensity = state.scene.fog.density;
      } else {
        fogType = 'LINEAR';
        fogNear = state.scene.fog.near;
        fogFar = state.scene.fog.far;
      }
    }
    return {
      backgroundColor: bg,
      environmentIntensity: typeof state.scene.environmentIntensity === 'number' ? state.scene.environmentIntensity : 1.0,
      hasEnvironment: !!state.scene.environment,
      fogType,
      fogColor,
      fogNear,
      fogFar,
      fogDensity,
    };
  }

  function sendSelectedObjectDetails(obj) {
    postToNative('object_details', serializeObjectDetails(obj));
  }

  function selectObjectByUuid(uuid) {
    state.selectedUuid = uuid || null;
    if (!state.scene) return;
    if (state.selectionBox) {
      state.scene.remove(state.selectionBox);
      state.selectionBox.dispose && state.selectionBox.dispose();
      state.selectionBox = null;
    }
    const obj = uuid ? state.scene.getObjectByProperty('uuid', uuid) : null;
    if (obj && !isStudioInternal(obj)) {
      if (obj.isMesh || obj.isGroup || obj.isSkinnedMesh || obj.isInstancedMesh) {
        try {
          const box = new THREE.BoxHelper(obj, 0xe89b3c);
          markInternal(box);
          state.selectionBox = box;
          state.scene.add(box);
        } catch (_) {}
      }
      if (state.transformControls) {
        if (state.transformTool !== 'SELECT') {
          state.transformControls.attach(obj);
          state.transformControls.visible = true;
          state.transformControls.enabled = true;
        } else {
          state.transformControls.detach();
          state.transformControls.visible = false;
          state.transformControls.enabled = false;
        }
      }
      sendSelectedObjectDetails(obj);
    } else {
      if (state.transformControls) {
        state.transformControls.detach();
        state.transformControls.visible = false;
        state.transformControls.enabled = false;
      }
      postToNative('object_details', null);
    }
  }

  function sendAnimationsList() {
    const clips = [];
    for (const [name, entry] of state.actions.entries()) {
      clips.push({
        name,
        duration: entry.clip ? entry.clip.duration : 1.0,
        time: entry.action ? entry.action.time : 0,
        playing: entry.action ? (!entry.action.paused && entry.action.isRunning()) : false,
      });
    }
    postToNative('animations_state', {
      clips,
      activeClip: state.activeClipName || (clips[0] ? clips[0].name : null),
      paused: state.animPaused,
      loop: state.animLoop,
      speed: state.animSpeed,
    });
  }

  function sendGpuCapabilities(renderer) {
    if (state.gpuInfoSent || !renderer) return;
    state.gpuInfoSent = true;
    try {
      const gl = renderer.getContext();
      const dbg = gl.getExtension('WEBGL_debug_renderer_info');
      const gpuRenderer = dbg ? gl.getParameter(dbg.UNMASKED_RENDERER_WEBGL) : gl.getParameter(gl.RENDERER);
      const gpuVendor = dbg ? gl.getParameter(dbg.UNMASKED_VENDOR_WEBGL) : gl.getParameter(gl.VENDOR);
      const webglVer = renderer.capabilities.isWebGL2 ? 'WebGL 2.0' : 'WebGL 1.0';
      postToNative('gpu_info', {
        renderer: String(gpuRenderer || 'Android GPU'),
        vendor: String(gpuVendor || 'Unknown'),
        webglVersion: webglVer,
        maxTextureSize: renderer.capabilities.maxTextureSize || 4096,
        maxAnisotropy: renderer.capabilities.getMaxAnisotropy ? renderer.capabilities.getMaxAnisotropy() : 4,
      });
    } catch (_) {}
  }

  // Patch AnimationMixer so ANY project's animations show up in native Animation Player
  const origClipAction = THREE.AnimationMixer.prototype.clipAction;
  THREE.AnimationMixer.prototype.clipAction = function(clip, optionalRoot, blendMode) {
    const action = origClipAction.call(this, clip, optionalRoot, blendMode);
    try {
      state.mixers.add(this);
      const key = (clip && clip.name) ? clip.name : `Clip_${state.actions.size + 1}`;
      state.actions.set(key, { mixer: this, action, clip });
      if (!state.activeClipName) state.activeClipName = key;
      sendAnimationsList();
    } catch (_) {}
    return action;
  };

  const origMixerUpdate = THREE.AnimationMixer.prototype.update;
  THREE.AnimationMixer.prototype.update = function(deltaTime) {
    state.mixers.add(this);
    if (state.paused || state.animPaused) return this;
    return origMixerUpdate.call(this, deltaTime * state.animSpeed);
  };

  // Track any project-created OrbitControls so orientation gizmo snapping & orbiting stays in sync
  if (OrbitControls && OrbitControls.prototype && typeof OrbitControls.prototype.update === 'function') {
    const origOrbitUpdate = OrbitControls.prototype.update;
    OrbitControls.prototype.update = function(deltaTime) {
      if (this !== state.studioOrbit) {
        state.projectOrbit = this;
      }
      if (state.cameraSnapAnim) {
        return false;
      }
      return origOrbitUpdate.call(this, deltaTime);
    };
  }

  function isPrimaryUserScene(scene, camera, renderer) {
    if (!scene || !scene.isScene || !camera || !camera.isCamera) return false;
    if (scene.userData && scene.userData.__isPostFXQuadScene__) return false;
    if (camera.isCubeCamera) return false;
    if (scene.constructor && scene.constructor.name === 'RoomEnvironment') return false;
    // Ignore FullScreenQuad ortho passes used by post-processing passes
    if (camera.isOrthographicCamera && camera.left === -1 && camera.right === 1 && scene.children.length <= 1) {
      return false;
    }
    // Ignore PMREMGenerator's internal 90-deg 1:1 cube-face camera renders into offscreen render targets
    if (renderer.getRenderTarget() !== null && camera.isPerspectiveCamera && camera.fov === 90 && Math.abs(camera.aspect - 1) < 0.001) {
      return false;
    }
    return true;
  }

  // Patch WebGLRenderer.prototype.render to capture scene/camera and drive studio features
  const origRender = THREE.WebGLRenderer.prototype.render;
  THREE.WebGLRenderer.prototype.render = function(scene, camera) {
    if (state.renderInProgress) {
      return origRender.call(this, scene, camera);
    }

    const now = performance.now();
    const renderTarget = this.getRenderTarget();
    const isOffscreen = renderTarget !== null;

    state.renderer = this;
    const isMain = isPrimaryUserScene(scene, camera, this);

    // Optional battery-saver FPS cap ONLY for direct-to-screen main renders (NEVER drop postprocessing/PMREM/offscreen passes!)
    if (!isOffscreen && isMain && state.fpsLimit > 0 && state.fpsLimit < 55) {
      const minInterval = 1000 / state.fpsLimit;
      if (now - state.lastFrameTs < minInterval * 0.9) {
        return;
      }
      state.lastFrameTs = now;
    }

    if (isMain) {
      if (state.scene !== scene) {
        state.scene = scene;
        state.hierarchyDirty = true;
      }
      if (camera && camera.isCamera) {
        state.camera = camera;
      }
      // Recover if camera aspect was initialized as NaN/0 during 0x0 initial layout
      if (camera.isPerspectiveCamera && (!Number.isFinite(camera.aspect) || camera.aspect <= 0)) {
        const w = window.innerWidth || 1;
        const h = window.innerHeight || 1;
        camera.aspect = w / h;
        camera.updateProjectionMatrix();
        this.setSize(w, h);
      }
    }

    setupCanvasInteractions(this);
    sendGpuCapabilities(this);

    const isActiveScenePass = isMain && scene === state.scene;
    const activeScene = isActiveScenePass ? state.scene : scene;
    const activeCam = isActiveScenePass ? getActiveCamera() : camera;

    if (isActiveScenePass) {
      ensureStudioHelpers(activeScene, state.camera, this);
      if (state.cameraSnapAnim) {
        stepCameraSnapAnim(now);
      } else if (state.studioOrbit && state.studioOrbit.enabled) {
        state.studioOrbit.update();
      }
      if (state.selectionBox && state.selectedUuid) {
        state.selectionBox.update();
      }
      emitCameraOrientation(activeCam || state.camera, now, false);
    }

    state.renderInProgress = true;
    try {
      if (isActiveScenePass && state.viewportLayout !== 'SINGLE') {
        const size = new THREE.Vector2();
        if (isOffscreen) {
          size.set(renderTarget.width, renderTarget.height);
        } else {
          this.getSize(size);
        }
        const splitX = Math.floor(size.x * state.splitRatio);
        const prevScissorTest = this.getScissorTest();
        this.setScissorTest(true);

        // Left half: Original or Material
        this.setScissor(0, 0, splitX, size.y);
        if (state.viewportLayout === 'DUAL_COMPARE') {
          const saved = applyOriginalStateTemporarily(true);
          origRender.call(this, activeScene, activeCam);
          restoreFromTemp(saved);
        } else {
          origRender.call(this, activeScene, activeCam);
        }

        // Right half: Wireframe or Modified
        this.setScissor(splitX, 0, size.x - splitX, size.y);
        if (state.viewportLayout === 'DUAL_WIREFRAME') {
          const prevOverride = activeScene.overrideMaterial;
          activeScene.overrideMaterial = state.wireOverrideMat;
          origRender.call(this, activeScene, activeCam);
          activeScene.overrideMaterial = prevOverride;
        } else {
          origRender.call(this, activeScene, activeCam);
        }

        this.setScissorTest(prevScissorTest);
      } else if (isActiveScenePass && state.shadingMode !== 'MATERIAL') {
        const prevOverride = activeScene.overrideMaterial;
        activeScene.overrideMaterial =
          state.shadingMode === 'SOLID' ? state.solidOverrideMat :
          state.shadingMode === 'WIREFRAME' ? state.wireOverrideMat :
          state.lightingOverrideMat;
        origRender.call(this, activeScene, activeCam);
        activeScene.overrideMaterial = prevOverride;
      } else {
        origRender.call(this, scene, activeCam || camera);
      }
    } finally {
      state.renderInProgress = false;
    }

    // Only count frames & telemetry on the main scene pass so EffectComposer multi-pass doesn't inflate FPS
    if (isActiveScenePass) {
      state.frameCount++;
      if (now - state.fpsAccumTs >= 500) {
        state.currentFps = Math.round((state.frameCount * 1000) / (now - state.fpsAccumTs));
        state.frameCount = 0;
        state.fpsAccumTs = now;
        const info = this.info;
        const memMB = (performance.memory && performance.memory.usedJSHeapSize)
          ? Math.round(performance.memory.usedJSHeapSize / (1024 * 1024)) : 0;
        postToNative('telemetry', {
          fps: state.currentFps,
          drawCalls: info.render.calls,
          triangles: info.render.triangles,
          geometries: info.memory.geometries,
          textures: info.memory.textures,
          memoryMb: memMB,
        });

        // Push animation time updates if clips exist
        if (state.actions.size > 0) {
          const activeEntry = state.actions.get(state.activeClipName);
          if (activeEntry && activeEntry.action) {
            postToNative('animation_tick', {
              activeClip: state.activeClipName,
              time: activeEntry.action.time,
              duration: activeEntry.clip ? activeEntry.clip.duration : 1.0,
            });
          }
        }
      }

      // Periodic hierarchy sync when dirty or every 2.2s
      if (state.scene && (state.hierarchyDirty || now - state.lastHierarchyTs > 2200)) {
        state.hierarchyDirty = false;
        state.lastHierarchyTs = now;
        postToNative('hierarchy', {
          nodes: serializeHierarchy(),
          environment: serializeEnvironment(),
        });
      }
    }
  };

  // Controlled command dispatcher invoked from Android Native RuntimeBridge
  window.__THREE_STUDIO_DISPATCH__ = function(cmd) {
    if (!cmd || typeof cmd !== 'object' || typeof cmd.action !== 'string') return;
    const p = cmd.payload || {};
    try {
      switch (cmd.action) {
        case 'set_paused':
          state.paused = !!p.paused;
          break;

        case 'set_shading':
          state.shadingMode = p.mode || 'MATERIAL';
          break;

        case 'set_camera_mode':
          state.activeCameraMode = p.mode || 'PERSPECTIVE';
          break;

        case 'set_viewport_layout':
          state.viewportLayout = p.layout || 'SINGLE';
          if (typeof p.splitRatio === 'number') state.splitRatio = Math.min(0.9, Math.max(0.1, p.splitRatio));
          break;

        case 'set_helpers':
          if (typeof p.showGrid === 'boolean') state.showGrid = p.showGrid;
          if (typeof p.showAxes === 'boolean') state.showAxes = p.showAxes;
          if (state.gridHelper) state.gridHelper.visible = state.showGrid;
          if (state.axesHelper) state.axesHelper.visible = state.showAxes;
          break;

        case 'set_navigation_mode':
          state.navigationMode = p.mode || 'HYBRID';
          if (state.studioOrbit) state.studioOrbit.enabled = (state.navigationMode === 'STUDIO_ORBIT');
          break;

        case 'set_transform_tool':
          state.transformTool = p.tool || 'SELECT';
          if (state.transformControls) {
            if (state.transformTool === 'SELECT') {
              state.transformControls.detach();
              state.transformControls.visible = false;
              state.transformControls.enabled = false;
            } else {
              const modeMap = { MOVE: 'translate', ROTATE: 'rotate', SCALE: 'scale' };
              state.transformControls.setMode(modeMap[state.transformTool] || 'translate');
              if (state.selectedUuid && state.scene) {
                const obj = state.scene.getObjectByProperty('uuid', state.selectedUuid);
                if (obj) {
                  captureOriginalIfNeeded(obj);
                  state.transformControls.attach(obj);
                  state.transformControls.visible = true;
                  state.transformControls.enabled = true;
                }
              }
            }
          }
          break;

        case 'select_object':
          selectObjectByUuid(p.uuid);
          break;

        case 'focus_selected':
          if (state.selectedUuid && state.scene) {
            const obj = state.scene.getObjectByProperty('uuid', state.selectedUuid);
            if (obj) focusOnObject(obj);
          }
          break;

        case 'camera_preset':
          if (state.camera) {
            const preset = String(p.preset || 'RESET').toUpperCase();
            if (preset === 'FRONT') {
              startCameraSnap(new THREE.Vector3(0, 0, 1));
            } else if (preset === 'BACK') {
              startCameraSnap(new THREE.Vector3(0, 0, -1));
            } else if (preset === 'RIGHT' || preset === 'SIDE') {
              startCameraSnap(new THREE.Vector3(1, 0, 0));
            } else if (preset === 'LEFT') {
              startCameraSnap(new THREE.Vector3(-1, 0, 0));
            } else if (preset === 'TOP') {
              startCameraSnap(new THREE.Vector3(0, 1, 0.0025));
            } else if (preset === 'BOTTOM') {
              startCameraSnap(new THREE.Vector3(0, -1, 0.0025));
            } else if (preset === 'ISO' || preset === 'ISO_NE') {
              startCameraSnap(new THREE.Vector3(1, 1, 1));
            } else if (preset === 'ISO_NW') {
              startCameraSnap(new THREE.Vector3(-1, 1, 1));
            } else if (preset === 'ISO_SW') {
              startCameraSnap(new THREE.Vector3(-1, 1, -1));
            } else if (preset === 'ISO_SE') {
              startCameraSnap(new THREE.Vector3(1, 1, -1));
            } else {
              startCameraSnap(new THREE.Vector3(4.5, 3.2, 5.5), new THREE.Vector3(0, 0.5, 0), 7.6);
            }
          }
          break;

        case 'orbit_camera_delta':
          if (state.camera) {
            state.cameraSnapAnim = null;
            const dYaw = Number(p.deltaYaw) || 0;
            const dPitch = Number(p.deltaPitch) || 0;
            const target = getActiveOrbitTarget();
            const offset = state.camera.position.clone().sub(target);
            const spherical = new THREE.Spherical().setFromVector3(offset);
            spherical.theta -= dYaw;
            spherical.phi = Math.min(Math.PI - 0.025, Math.max(0.025, spherical.phi - dPitch));
            offset.setFromSpherical(spherical);
            applyOrbitCameraPosition(target.clone().add(offset), target);
            const nowTs = performance.now();
            if (state.paused && state.renderer && state.scene) {
              origRender.call(state.renderer, state.scene, getActiveCamera());
            }
            emitCameraOrientation(getActiveCamera(), nowTs, true);
          }
          break;

        case 'camera_nudge':
          if (state.camera) {
            state.cameraSnapAnim = null;
            const dx = Number(p.dx) || 0;
            const dy = Number(p.dy) || 0;
            const dz = Number(p.dz) || 0;
            const target = getActiveOrbitTarget();
            state.camera.position.x += dx;
            state.camera.position.y += dy;
            state.camera.position.z += dz;
            state.camera.lookAt(target);
            emitCameraOrientation(getActiveCamera(), performance.now(), true);
          }
          break;

        case 'update_object': {
          if (!state.scene || !p.uuid) break;
          const obj = state.scene.getObjectByProperty('uuid', p.uuid);
          if (!obj) break;
          captureOriginalIfNeeded(obj);
          const degToRad = Math.PI / 180;
          if (typeof p.name === 'string') obj.name = p.name;
          if (typeof p.visible === 'boolean') obj.visible = p.visible;
          if (typeof p.castShadow === 'boolean') obj.castShadow = p.castShadow;
          if (typeof p.receiveShadow === 'boolean') obj.receiveShadow = p.receiveShadow;
          if (typeof p.renderOrder === 'number') obj.renderOrder = p.renderOrder;
          if (typeof p.frustumCulled === 'boolean') obj.frustumCulled = p.frustumCulled;
          if (typeof p.layersMask === 'number') obj.layers.mask = p.layersMask;
          if (Array.isArray(p.position) && p.position.length === 3) {
            obj.position.set(Number(p.position[0]), Number(p.position[1]), Number(p.position[2]));
          }
          if (Array.isArray(p.rotation) && p.rotation.length === 3) {
            obj.rotation.set(Number(p.rotation[0]) * degToRad, Number(p.rotation[1]) * degToRad, Number(p.rotation[2]) * degToRad);
          }
          if (Array.isArray(p.scale) && p.scale.length === 3) {
            obj.scale.set(Number(p.scale[0]), Number(p.scale[1]), Number(p.scale[2]));
          }
          state.modifiedUuids.add(obj.uuid);
          state.hierarchyDirty = true;
          sendSelectedObjectDetails(obj);
          break;
        }

        case 'update_material': {
          if (!state.scene || !p.uuid) break;
          const obj = state.scene.getObjectByProperty('uuid', p.uuid);
          const mat = obj ? (Array.isArray(obj.material) ? obj.material[0] : obj.material) : null;
          if (!mat) break;
          captureOriginalIfNeeded(obj);
          if (typeof p.color === 'string' && mat.color) mat.color.set(p.color);
          if (typeof p.roughness === 'number' && 'roughness' in mat) mat.roughness = p.roughness;
          if (typeof p.metalness === 'number' && 'metalness' in mat) mat.metalness = p.metalness;
          if (typeof p.opacity === 'number') mat.opacity = p.opacity;
          if (typeof p.transparent === 'boolean') mat.transparent = p.transparent;
          if (typeof p.emissive === 'string' && mat.emissive) mat.emissive.set(p.emissive);
          if (typeof p.emissiveIntensity === 'number' && 'emissiveIntensity' in mat) mat.emissiveIntensity = p.emissiveIntensity;
          if (typeof p.wireframe === 'boolean' && 'wireframe' in mat) mat.wireframe = p.wireframe;
          mat.needsUpdate = true;
          state.modifiedUuids.add(obj.uuid);
          sendSelectedObjectDetails(obj);
          break;
        }

        case 'replace_texture': {
          if (!state.scene || !p.uuid || !p.url) break;
          const obj = state.scene.getObjectByProperty('uuid', p.uuid);
          const mat = obj ? (Array.isArray(obj.material) ? obj.material[0] : obj.material) : null;
          if (!mat) break;
          const slot = p.slot || 'map';
          state.textureLoader.load(p.url, (tex) => {
            if (slot === 'map') tex.colorSpace = THREE.SRGBColorSpace;
            tex.wrapS = THREE.RepeatWrapping;
            tex.wrapT = THREE.RepeatWrapping;
            mat[slot] = tex;
            mat.needsUpdate = true;
            state.modifiedUuids.add(obj.uuid);
            sendSelectedObjectDetails(obj);
            postToNative('console', { level: 'INFO', message: `Applied texture to ${obj.name || obj.type}.${slot}` });
          });
          break;
        }

        case 'update_light': {
          if (!state.scene || !p.uuid) break;
          const light = state.scene.getObjectByProperty('uuid', p.uuid);
          if (!light || !light.isLight) break;
          captureOriginalIfNeeded(light);
          if (typeof p.color === 'string' && light.color) light.color.set(p.color);
          if (typeof p.intensity === 'number') light.intensity = p.intensity;
          if (typeof p.castShadow === 'boolean') light.castShadow = p.castShadow;
          if (typeof p.shadowMapSize === 'number' && light.shadow) {
            light.shadow.mapSize.set(p.shadowMapSize, p.shadowMapSize);
            if (light.shadow.map) { light.shadow.map.dispose(); light.shadow.map = null; }
          }
          state.modifiedUuids.add(light.uuid);
          sendSelectedObjectDetails(light);
          break;
        }

        case 'add_light': {
          if (!state.scene) break;
          let light = null;
          const kind = p.lightType || 'PointLight';
          if (kind === 'AmbientLight') light = new THREE.AmbientLight(0xffffff, 0.8);
          else if (kind === 'DirectionalLight') {
            light = new THREE.DirectionalLight(0xfff4e0, 2.0);
            light.position.set(4, 6, 4);
            light.castShadow = true;
          } else if (kind === 'SpotLight') {
            light = new THREE.SpotLight(0xffe4b5, 4.0);
            light.position.set(0, 6, 3);
            light.castShadow = true;
          } else if (kind === 'HemisphereLight') {
            light = new THREE.HemisphereLight(0xaad4ff, 0x2a221c, 1.0);
          } else if (kind === 'RectAreaLight') {
            light = new THREE.RectAreaLight(0xffffff, 3.0, 4, 4);
            light.position.set(0, 4, 4);
          } else {
            light = new THREE.PointLight(0xe89b3c, 3.0, 20);
            light.position.set(2, 3, 2);
          }
          light.name = `Studio_${kind}`;
          state.scene.add(light);
          state.modifiedUuids.add(light.uuid);
          state.hierarchyDirty = true;
          selectObjectByUuid(light.uuid);
          break;
        }

        case 'update_environment': {
          if (!state.scene) break;
          if (typeof p.backgroundColor === 'string') {
            state.scene.background = new THREE.Color(p.backgroundColor);
          }
          if (typeof p.environmentIntensity === 'number') {
            state.scene.environmentIntensity = p.environmentIntensity;
          }
          if (p.fogType === 'NONE') {
            state.scene.fog = null;
          } else if (p.fogType === 'LINEAR') {
            state.scene.fog = new THREE.Fog(p.fogColor || '#141619', Number(p.fogNear) || 5, Number(p.fogFar) || 40);
          } else if (p.fogType === 'EXP2') {
            state.scene.fog = new THREE.FogExp2(p.fogColor || '#141619', Number(p.fogDensity) || 0.03);
          }
          state.hierarchyDirty = true;
          break;
        }

        case 'load_hdr_env': {
          if (!state.scene || !state.renderer || !p.url) break;
          if (!state.pmremGenerator) {
            state.pmremGenerator = new THREE.PMREMGenerator(state.renderer);
            state.pmremGenerator.compileEquirectangularShader();
          }
          const isExr = String(p.format || '').toLowerCase() === 'exr';
          const loader = isExr ? new EXRLoader() : new RGBELoader();
          loader.load(p.url, (tex) => {
            const envRT = state.pmremGenerator.fromEquirectangular(tex);
            state.scene.environment = envRT.texture;
            if (p.asBackground) state.scene.background = envRT.texture;
            tex.dispose();
            state.hierarchyDirty = true;
            postToNative('console', { level: 'INFO', message: `Loaded ${isExr ? 'EXR' : 'HDR'} environment map.` });
          });
          break;
        }

        case 'reset_overrides': {
          applyOriginalStateTemporarily(true);
          state.modifiedUuids.clear();
          state.hierarchyDirty = true;
          if (state.selectedUuid && state.scene) {
            sendSelectedObjectDetails(state.scene.getObjectByProperty('uuid', state.selectedUuid));
          }
          break;
        }

        case 'animation_control': {
          if (typeof p.loop === 'boolean') {
            state.animLoop = p.loop;
            for (const entry of state.actions.values()) {
              entry.action.setLoop(state.animLoop ? THREE.LoopRepeat : THREE.LoopOnce, Infinity);
            }
          }
          if (typeof p.speed === 'number') state.animSpeed = p.speed;
          if (p.clipName && state.actions.has(p.clipName)) {
            state.activeClipName = p.clipName;
            for (const [k, entry] of state.actions.entries()) {
              if (k === p.clipName) {
                entry.action.reset().play();
                entry.action.paused = false;
              } else {
                entry.action.stop();
              }
            }
            state.animPaused = false;
          }
          if (p.command === 'PLAY') {
            state.animPaused = false;
            const e = state.actions.get(state.activeClipName);
            if (e) { e.action.paused = false; e.action.play(); }
          } else if (p.command === 'PAUSE') {
            state.animPaused = true;
          } else if (p.command === 'STOP') {
            state.animPaused = true;
            const e = state.actions.get(state.activeClipName);
            if (e) { e.action.time = 0; e.mixer.update(0); }
          } else if (p.command === 'SCRUB' && typeof p.time === 'number') {
            const e = state.actions.get(state.activeClipName);
            if (e) {
              e.action.paused = false;
              e.action.time = p.time;
              origMixerUpdate.call(e.mixer, 0);
            }
          }
          sendAnimationsList();
          break;
        }

        case 'apply_performance': {
          if (typeof p.fpsLimit === 'number') state.fpsLimit = p.fpsLimit;
          if (typeof p.resolutionScale === 'number') {
            state.resolutionScale = Math.min(2.0, Math.max(0.5, p.resolutionScale));
            if (state.renderer) {
              state.renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2.0) * state.resolutionScale);
            }
          }
          if (typeof p.shadowsEnabled === 'boolean' && state.renderer) {
            state.renderer.shadowMap.enabled = p.shadowsEnabled;
          }
          break;
        }

        case 'capture_screenshot': {
          if (!state.renderer) break;
          if (state.scene && state.camera) {
            origRender.call(state.renderer, state.scene, getActiveCamera());
          }
          const dataUrl = state.renderer.domElement.toDataURL('image/png');
          postToNative('screenshot_result', { dataUrl, purpose: p.purpose || 'save' });
          break;
        }

        case 'export_scene': {
          if (!state.scene) {
            postToNative('export_scene_result', { error: 'No active scene to export.' });
            break;
          }
          const format = p.format || 'GLB';
          const prevGrid = state.gridHelper ? state.gridHelper.visible : false;
          const prevAxes = state.axesHelper ? state.axesHelper.visible : false;
          const prevBox = state.selectionBox ? state.selectionBox.visible : false;
          if (state.gridHelper) state.gridHelper.visible = false;
          if (state.axesHelper) state.axesHelper.visible = false;
          if (state.selectionBox) state.selectionBox.visible = false;

          const restoreHelpers = () => {
            if (state.gridHelper) state.gridHelper.visible = prevGrid;
            if (state.axesHelper) state.axesHelper.visible = prevAxes;
            if (state.selectionBox) state.selectionBox.visible = prevBox;
          };

          if (format === 'THREE_JSON') {
            const jsonStr = JSON.stringify(state.scene.toJSON(), null, 2);
            restoreHelpers();
            postToNative('export_scene_result', { format, textData: jsonStr });
          } else {
            const exporter = new GLTFExporter();
            exporter.parse(
              state.scene,
              (result) => {
                restoreHelpers();
                if (result instanceof ArrayBuffer) {
                  const bytes = new Uint8Array(result);
                  let binary = '';
                  const chunk = 0x8000;
                  for (let i = 0; i < bytes.length; i += chunk) {
                    binary += String.fromCharCode.apply(null, bytes.subarray(i, i + chunk));
                  }
                  postToNative('export_scene_result', { format: 'GLB', base64Data: btoa(binary) });
                } else {
                  postToNative('export_scene_result', { format: 'GLTF', textData: JSON.stringify(result, null, 2) });
                }
              },
              (err) => {
                restoreHelpers();
                postToNative('export_scene_result', { error: String(err && err.message ? err.message : err) });
              },
              { binary: format === 'GLB', onlyVisible: true }
            );
          }
          break;
        }

        case 'request_sync':
          state.hierarchyDirty = true;
          sendAnimationsList();
          break;
      }
    } catch (err) {
      postToNative('console', {
        level: 'ERROR',
        message: `Studio command '${cmd.action}' failed: ${err.message || err}`,
        stack: err.stack || '',
      });
    }
  };

  postToNative('harness_ready', { threeRevision: THREE.REVISION });
})();

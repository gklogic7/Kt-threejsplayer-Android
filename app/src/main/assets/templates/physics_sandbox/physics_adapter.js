// Unified Dual-Engine Offline Physics Adapter (Rapier 3D WASM + Cannon-es JS)
// Selects engine according to Studio Settings (window.__THREE_STUDIO_PHYSICS_ENGINE__: 'auto' | 'rapier' | 'cannon').

export async function createPhysicsWorld(preferredMode) {
  const mode = (preferredMode || window.__THREE_STUDIO_PHYSICS_ENGINE__ || 'auto').toLowerCase();

  if (mode === 'cannon') {
    return await initCannonAdapter();
  }

  // 'auto' or 'rapier': try bundled Rapier 3D WASM first, fallback smoothly to Cannon-es JS
  if (typeof WebAssembly === 'object') {
    try {
      return await initRapierAdapter();
    } catch (err) {
      console.warn('Rapier 3D WASM unavailable, falling back to Cannon-es JS:', err && err.message ? err.message : err);
    }
  } else if (mode === 'rapier') {
    console.warn('WebAssembly is not available in this WebView; falling back to Cannon-es JS.');
  }

  return await initCannonAdapter();
}

async function initRapierAdapter() {
  const mod = await import('@dimforge/rapier3d-compat');
  const RAPIER = mod.default || mod;
  await RAPIER.init();

  let world = new RAPIER.World({ x: 0, y: -9.81, z: 0 });
  const dynamicBodies = new Set();

  function resetWorld() {
    dynamicBodies.clear();
    if (world && typeof world.free === 'function') {
      world.free();
    }
    world = new RAPIER.World({ x: 0, y: -9.81, z: 0 });
  }

  function addStaticBox(pos, halfExtents) {
    const rbDesc = RAPIER.RigidBodyDesc.fixed().setTranslation(pos.x, pos.y, pos.z);
    const body = world.createRigidBody(rbDesc);
    const colDesc = RAPIER.ColliderDesc.cuboid(halfExtents.x, halfExtents.y, halfExtents.z)
      .setFriction(0.65)
      .setRestitution(0.28);
    world.createCollider(colDesc, body);
    return body;
  }

  function attachDynamic(desc, colDesc, vel) {
    const body = world.createRigidBody(desc);
    world.createCollider(colDesc, body);
    if (vel) {
      body.setLinvel({ x: vel.x, y: vel.y, z: vel.z }, true);
    }
    dynamicBodies.add(body);
    return body;
  }

  function buildBodyDesc(pos, quat, angVel) {
    const desc = RAPIER.RigidBodyDesc.dynamic()
      .setTranslation(pos.x, pos.y, pos.z)
      .setLinearDamping(0.08)
      .setAngularDamping(0.12);
    if (quat) {
      desc.setRotation({ x: quat.x, y: quat.y, z: quat.z, w: quat.w });
    }
    if (angVel) {
      desc.setAngvel({ x: angVel.x, y: angVel.y, z: angVel.z });
    }
    return desc;
  }

  return {
    engineName: 'RAPIER WASM',
    resetWorld,
    addStaticBox,
    addDynamicBox(pos, halfExtents, mass = 1.0, quat = null, vel = null, angVel = null) {
      const desc = buildBodyDesc(pos, quat, angVel);
      const col = RAPIER.ColliderDesc.cuboid(halfExtents.x, halfExtents.y, halfExtents.z)
        .setMass(mass)
        .setFriction(0.55)
        .setRestitution(0.24);
      return attachDynamic(desc, col, vel);
    },
    addDynamicSphere(pos, radius, mass = 1.4, vel = null, angVel = null) {
      const desc = buildBodyDesc(pos, null, angVel);
      const col = RAPIER.ColliderDesc.ball(radius)
        .setMass(mass)
        .setFriction(0.42)
        .setRestitution(0.45);
      return attachDynamic(desc, col, vel);
    },
    addDynamicCylinder(pos, radius, height, mass = 1.1, quat = null, vel = null, angVel = null) {
      const desc = buildBodyDesc(pos, quat, angVel);
      const col = RAPIER.ColliderDesc.cylinder(height * 0.5, radius)
        .setMass(mass)
        .setFriction(0.5)
        .setRestitution(0.28);
      return attachDynamic(desc, col, vel);
    },
    removeBody(body) {
      if (!body) return;
      dynamicBodies.delete(body);
      try {
        world.removeRigidBody(body);
      } catch (_) {}
    },
    applyImpulse(body, impulse) {
      if (!body) return;
      body.applyImpulse({ x: impulse.x, y: impulse.y, z: impulse.z }, true);
    },
    step(dt) {
      world.timestep = Math.min(Math.max(dt, 1 / 120), 1 / 30);
      world.step();
    },
    syncMesh(body, mesh) {
      const t = body.translation();
      const r = body.rotation();
      mesh.position.set(t.x, t.y, t.z);
      mesh.quaternion.set(r.x, r.y, r.z, r.w);
    },
    bodyCount() {
      return dynamicBodies.size;
    }
  };
}

async function initCannonAdapter() {
  const CANNON = await import('cannon-es');

  let world = null;
  let defaultMat = null;
  const dynamicBodies = new Set();

  function createFreshWorld() {
    dynamicBodies.clear();
    world = new CANNON.World({ gravity: new CANNON.Vec3(0, -9.81, 0) });
    world.broadphase = new CANNON.SAPBroadphase(world);
    world.allowSleep = true;
    world.solver.iterations = 10;
    defaultMat = new CANNON.Material('studioMat');
    const contactMat = new CANNON.ContactMaterial(defaultMat, defaultMat, {
      friction: 0.48,
      restitution: 0.30
    });
    world.addContactMaterial(contactMat);
    world.defaultContactMaterial = contactMat;
  }

  createFreshWorld();

  function addStaticBox(pos, halfExtents) {
    const body = new CANNON.Body({
      mass: 0,
      material: defaultMat,
      shape: new CANNON.Box(new CANNON.Vec3(halfExtents.x, halfExtents.y, halfExtents.z)),
      position: new CANNON.Vec3(pos.x, pos.y, pos.z)
    });
    world.addBody(body);
    return body;
  }

  function addDynamic(shape, pos, mass, quat, vel, angVel) {
    const body = new CANNON.Body({
      mass,
      material: defaultMat,
      shape,
      position: new CANNON.Vec3(pos.x, pos.y, pos.z),
      linearDamping: 0.06,
      angularDamping: 0.12
    });
    if (quat) body.quaternion.set(quat.x, quat.y, quat.z, quat.w);
    if (vel) body.velocity.set(vel.x, vel.y, vel.z);
    if (angVel) body.angularVelocity.set(angVel.x, angVel.y, angVel.z);
    body.sleepSpeedLimit = 0.08;
    body.sleepTimeLimit = 1.2;
    world.addBody(body);
    dynamicBodies.add(body);
    return body;
  }

  return {
    engineName: 'CANNON JS',
    resetWorld: createFreshWorld,
    addStaticBox,
    addDynamicBox(pos, halfExtents, mass = 1.0, quat = null, vel = null, angVel = null) {
      return addDynamic(
        new CANNON.Box(new CANNON.Vec3(halfExtents.x, halfExtents.y, halfExtents.z)),
        pos, mass, quat, vel, angVel
      );
    },
    addDynamicSphere(pos, radius, mass = 1.4, vel = null, angVel = null) {
      return addDynamic(new CANNON.Sphere(radius), pos, mass, null, vel, angVel);
    },
    addDynamicCylinder(pos, radius, height, mass = 1.1, quat = null, vel = null, angVel = null) {
      return addDynamic(new CANNON.Cylinder(radius, radius, height, 14), pos, mass, quat, vel, angVel);
    },
    removeBody(body) {
      if (!body) return;
      dynamicBodies.delete(body);
      try {
        world.removeBody(body);
      } catch (_) {}
    },
    applyImpulse(body, impulse) {
      if (!body) return;
      body.wakeUp();
      body.applyImpulse(new CANNON.Vec3(impulse.x, impulse.y, impulse.z));
    },
    step(dt) {
      world.step(1 / 60, Math.min(dt, 0.05), 3);
    },
    syncMesh(body, mesh) {
      mesh.position.set(body.position.x, body.position.y, body.position.z);
      mesh.quaternion.set(body.quaternion.x, body.quaternion.y, body.quaternion.z, body.quaternion.w);
    },
    bodyCount() {
      return dynamicBodies.size;
    }
  };
}

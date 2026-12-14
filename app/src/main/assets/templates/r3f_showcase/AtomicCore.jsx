import React, { useRef, useState } from 'react';
import { useFrame } from '@react-three/fiber';
import { Float } from '@react-three/drei';

export function AtomicCore() {
  const ring1 = useRef();
  const ring2 = useRef();
  const ring3 = useRef();
  const core = useRef();
  const [boosted, setBoosted] = useState(false);

  useFrame((state, delta) => {
    const speed = boosted ? 2.4 : 1.0;
    if (ring1.current) ring1.current.rotation.z += delta * 0.75 * speed;
    if (ring2.current) ring2.current.rotation.y += delta * 0.9 * speed;
    if (ring3.current) ring3.current.rotation.x -= delta * 0.65 * speed;
    if (core.current) {
      core.current.rotation.y += delta * 0.45 * speed;
      core.current.rotation.x = Math.sin(state.clock.elapsedTime * 0.8) * 0.25;
    }
  });

  return (
    <Float speed={1.8} rotationIntensity={0.4} floatIntensity={0.5}>
      <group name="R3F_Atomic_Assembly" position={[0, 1.55, 0]}>
        {/* Metallic Faceted Core — click/tap to toggle orbital speed */}
        <mesh
          ref={core}
          name="R3F_Metallic_Core"
          castShadow
          receiveShadow
          onClick={() => setBoosted((b) => !b)}
        >
          <icosahedronGeometry args={[0.72, 0]} />
          <meshStandardMaterial
            color={boosted ? '#e89b3c' : '#2a3038'}
            roughness={0.18}
            metalness={0.92}
            flatShading
          />
        </mesh>

        {/* Orbital Ring 1 — Electric Cyan */}
        <mesh ref={ring1} name="Orbital_Ring_Cyan" rotation={[Math.PI / 3, 0.3, 0]} castShadow>
          <torusGeometry args={[1.45, 0.045, 20, 96]} />
          <meshStandardMaterial
            color="#4fc3f7"
            emissive="#1e88e5"
            emissiveIntensity={1.25}
            roughness={0.2}
            metalness={0.85}
          />
        </mesh>

        {/* Orbital Ring 2 — Warm Amber */}
        <mesh ref={ring2} name="Orbital_Ring_Amber" rotation={[-Math.PI / 3, -0.4, 0.5]} castShadow>
          <torusGeometry args={[1.45, 0.045, 20, 96]} />
          <meshStandardMaterial
            color="#e89b3c"
            emissive="#c27418"
            emissiveIntensity={1.15}
            roughness={0.2}
            metalness={0.85}
          />
        </mesh>

        {/* Orbital Ring 3 — Titanium Horizontal */}
        <mesh ref={ring3} name="Orbital_Ring_Horizontal" rotation={[Math.PI / 2, 0.15, 0]} castShadow>
          <torusGeometry args={[1.62, 0.032, 16, 96]} />
          <meshStandardMaterial
            color="#88d8f7"
            emissive="#3b82c4"
            emissiveIntensity={0.85}
            roughness={0.22}
            metalness={0.85}
          />
        </mesh>
      </group>
    </Float>
  );
}

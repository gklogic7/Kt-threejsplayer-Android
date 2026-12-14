import React from 'react';
import { createRoot } from 'react-dom/client';
import { Canvas } from '@react-three/fiber';
import { OrbitControls, Environment, Sparkles, ContactShadows } from '@react-three/drei';
import { AtomicCore } from './AtomicCore.jsx';

function App() {
  return (
    <Canvas
      shadows
      dpr={[1, 2]}
      gl={{ antialias: true, preserveDrawingBuffer: true }}
      camera={{ position: [4.2, 2.8, 5.2], fov: 45 }}
    >
      <color attach="background" args={['#141619']} />
      <fog attach="fog" args={['#141619', 12, 32]} />

      <hemisphereLight name="R3F_HemisphereLight" args={['#dbe8ff', '#26211c', 0.75]} />
      <directionalLight
        name="R3F_KeyLight"
        position={[5, 8, 5]}
        intensity={2.4}
        castShadow
        shadow-mapSize={[1024, 1024]}
      />
      <pointLight name="R3F_CyanAccent" position={[-4, 3, -3]} intensity={12} color="#4fc3f7" />
      <pointLight name="R3F_AmberAccent" position={[4, 2, -2]} intensity={12} color="#e89b3c" />

      <Environment preset="studio" />
      <AtomicCore />
      <Sparkles count={80} scale={[6, 4, 6]} size={0.07} color="#e89b3c" />
      <ContactShadows position={[0, 0.01, 0]} opacity={0.5} scale={12} />

      <mesh name="R3F_Studio_Floor" rotation={[-Math.PI / 2, 0, 0]} receiveShadow>
        <circleGeometry args={[12, 64]} />
        <meshStandardMaterial color="#1a1d22" roughness={0.65} metalness={0.25} />
      </mesh>

      <OrbitControls enableDamping dampingFactor={0.06} target={[0, 1.4, 0]} />
    </Canvas>
  );
}

console.info('React Three Fiber (R3F) + Drei showcase mounted 100% offline.');
createRoot(document.getElementById('root')).render(<App />);

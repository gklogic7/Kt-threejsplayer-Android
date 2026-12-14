// Offline JSX / TSX / TypeScript ES-Module Compiler & Loader for React Three Fiber projects.
// Uses bundled Sucrase compiler (zero network calls) and maps relative imports to compiled Blob URLs.
import { transform } from '../react/sucrase.mjs';
import React from 'react';
import { createRoot } from 'react-dom/client';
import { Canvas } from '@react-three/fiber';

const compiledCache = new Map(); // absoluteUrl -> blobUrl
const injectedCss = new Set();

function getLibsBase() {
  return window.__THREE_STUDIO_LIBS_BASE__ || 'https://project.threejsplayer.local/__studio_libs__';
}

function getThreeVersion() {
  return window.__THREE_STUDIO_VERSION__ || 'v0.170.0';
}

function isRelative(spec) {
  return spec.startsWith('./') || spec.startsWith('../') || spec.startsWith('/');
}

function resolveUrl(baseUrl, spec) {
  return new URL(spec, baseUrl).href;
}

function rewriteBareSpecifier(spec) {
  const libsBase = getLibsBase();
  const ver = getThreeVersion();
  const reactBase = `${libsBase}/react`;
  const physicsBase = `${libsBase}/physics`;
  const threeBase = `${libsBase}/${ver}`;

  if (spec === 'react') return `${reactBase}/react.mjs`;
  if (spec === 'react/jsx-runtime' || spec === 'react/jsx-dev-runtime') return `${reactBase}/jsx-runtime.mjs`;
  if (spec === 'react-dom') return `${reactBase}/react-dom.mjs`;
  if (spec === 'react-dom/client') return `${reactBase}/react-dom-client.mjs`;
  if (spec === '@react-three/fiber') return `${reactBase}/r3f.mjs`;
  if (spec === '@react-three/drei') return `${reactBase}/drei.mjs`;
  if (spec === 'cannon-es' || spec === 'cannon') return `${physicsBase}/cannon-es.mjs`;
  if (spec === '@dimforge/rapier3d-compat' || spec === '@dimforge/rapier3d') return `${physicsBase}/rapier3d-compat.mjs`;
  if (spec === 'three' || spec === 'three/build/three.core.js' || spec === 'three/build/three.module.js') {
    return `${threeBase}/build/three.module.js`;
  }
  const ensureJs = (p) => (/\.[a-zA-Z0-9]+$/.test(p) ? p : `${p}.js`);
  if (spec.startsWith('three/addons/')) return `${threeBase}/addons/` + ensureJs(spec.slice('three/addons/'.length));
  if (spec.startsWith('three/examples/jsm/')) return `${threeBase}/addons/` + ensureJs(spec.slice('three/examples/jsm/'.length));
  if (spec.startsWith('three/jsm/')) return `${threeBase}/addons/` + ensureJs(spec.slice('three/jsm/'.length));
  return spec;
}

async function fetchWithExtensionFallback(url) {
  const candidates = [url];
  const hasExt = /\.[a-zA-Z0-9]+$/.test(new URL(url).pathname);
  if (!hasExt) {
    candidates.push(url + '.jsx', url + '.tsx', url + '.js', url + '.ts', url + '.mjs', url + '/index.jsx', url + '/index.tsx', url + '/index.js');
  }
  for (const cand of candidates) {
    const resp = await fetch(cand);
    if (resp.ok) {
      return { url: cand, text: await resp.text() };
    }
  }
  throw new Error('Could not resolve offline module: ' + url);
}

async function compileModuleGraph(entryUrl) {
  if (compiledCache.has(entryUrl)) return compiledCache.get(entryUrl);

  const { url: resolvedUrl, text: rawCode } = await fetchWithExtensionFallback(entryUrl);
  if (compiledCache.has(resolvedUrl)) return compiledCache.get(resolvedUrl);

  const pathname = new URL(resolvedUrl).pathname.toLowerCase();

  // CSS module side-effect injection (Vite-style `import './styles.css'`)
  if (pathname.endsWith('.css')) {
    if (!injectedCss.has(resolvedUrl)) {
      injectedCss.add(resolvedUrl);
      const style = document.createElement('style');
      style.textContent = rawCode;
      document.head.appendChild(style);
    }
    const emptyBlob = URL.createObjectURL(new Blob(['export default {};'], { type: 'application/javascript' }));
    compiledCache.set(resolvedUrl, emptyBlob);
    return emptyBlob;
  }

  // JSON import support
  if (pathname.endsWith('.json')) {
    const jsonBlob = URL.createObjectURL(new Blob([`export default ${rawCode};`], { type: 'application/javascript' }));
    compiledCache.set(resolvedUrl, jsonBlob);
    return jsonBlob;
  }

  // Transpile JSX / TSX / TS via bundled offline Sucrase
  const needsTransform = pathname.endsWith('.jsx') || pathname.endsWith('.tsx') || pathname.endsWith('.ts') || rawCode.includes('</');
  let jsCode = rawCode;
  if (needsTransform) {
    const transforms = [];
    if (pathname.endsWith('.tsx') || pathname.endsWith('.ts')) transforms.push('typescript');
    if (pathname.endsWith('.jsx') || pathname.endsWith('.tsx') || rawCode.includes('</')) transforms.push('jsx');
    if (transforms.length > 0) {
      jsCode = transform(rawCode, {
        transforms,
        jsxRuntime: 'automatic',
        production: true,
        filePath: resolvedUrl
      }).code;
    }
  }

  // Safe ES module import/export specifier matcher (does not cross semicolons)
  const importRegex = /((?:^|[\n;])\s*(?:import|export)\s+(?:[^;"'\n]*?\s+from\s+)?|import\s*\(\s*)(['"])([^'"]+)\2/g;
  const matches = [...jsCode.matchAll(importRegex)];
  const replacements = new Map();

  for (const m of matches) {
    const spec = m[3];
    if (replacements.has(spec)) continue;
    if (isRelative(spec)) {
      const childAbs = resolveUrl(resolvedUrl, spec);
      const childBlob = await compileModuleGraph(childAbs);
      replacements.set(spec, childBlob);
    } else {
      replacements.set(spec, rewriteBareSpecifier(spec));
    }
  }

  const rewritten = jsCode.replace(importRegex, (full, prefix, quote, spec) => {
    const target = replacements.get(spec) || spec;
    return `${prefix}${quote}${target}${quote}`;
  });

  const blobUrl = URL.createObjectURL(new Blob([rewritten], { type: 'application/javascript' }));
  compiledCache.set(entryUrl, blobUrl);
  compiledCache.set(resolvedUrl, blobUrl);
  return blobUrl;
}

export async function loadJsxEntry(entryRelPath, autoMountStandalone = false) {
  try {
    const absUrl = new URL(entryRelPath, window.location.href).href;
    const blobUrl = await compileModuleGraph(absUrl);
    const mod = await import(blobUrl);

    // If user imported a standalone App.jsx / Scene.tsx that only exports default without mounting to #root:
    const rootEl = document.getElementById('root');
    if (autoMountStandalone && rootEl && rootEl.childElementCount === 0 && typeof mod.default === 'function') {
      const Comp = mod.default;
      const root = createRoot(rootEl);
      const srcHint = String(Comp);
      const rendersOwnCanvas = srcHint.includes('Canvas') || srcHint.includes('canvas');
      if (rendersOwnCanvas) {
        root.render(React.createElement(Comp));
      } else {
        root.render(
          React.createElement(
            Canvas,
            { shadows: true, dpr: [1, 2], camera: { position: [4, 3, 5], fov: 45 } },
            React.createElement(Comp)
          )
        );
      }
    }
  } catch (err) {
    const msg = err && err.message ? err.message : String(err);
    console.error('React Three Fiber JSX/TSX runtime error:', msg, err && err.stack ? err.stack : '');
    const rootEl = document.getElementById('root') || document.body;
    if (rootEl && rootEl.childElementCount === 0) {
      const box = document.createElement('div');
      box.style.cssText = 'position:fixed;inset:16px;display:flex;align-items:center;justify-content:center;color:#E89B3C;font-family:monospace;font-size:13px;background:#1A1D22;border:1px solid #353B45;border-radius:8px;padding:16px;white-space:pre-wrap;z-index:9999;';
      box.textContent = 'React Three Fiber Runtime Error:\n' + msg;
      rootEl.appendChild(box);
    }
  }
}

window.__THREE_STUDIO_LOAD_JSX__ = loadJsxEntry;

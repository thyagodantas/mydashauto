// Converts model/src/tracker.glb into app/src/main/assets/car.bin.
// Source axes: x left, y backwards, z up, inches. Output: x forward, y left, z up, metres.
// Output vertex: pos3 normal3 material a b ao (10 floats).
import fs from 'node:fs';
const src = fs.readFileSync(new URL('src/tracker.glb', import.meta.url));
const jl = src.readUInt32LE(12), j = JSON.parse(src.subarray(20, 20 + jl)), bin = src.subarray(28 + jl);
const S = .0254, CX = -.21, CY = 1.007;
const [BODY, PLASTIC, CHROME, HEAD, TAIL, , , TIRE, RIM, GOLD, GLASS, , , SILVER] = Array(14).keys();
const MAT = { 1: RIM, 3: CHROME, 4: SILVER, 5: TIRE, 7: PLASTIC, 8: SILVER, 10: GLASS, 11: GLASS, 12: TAIL, 15: BODY, 16: PLASTIC, 17: GOLD, 19: SILVER, 20: SILVER, 21: PLASTIC, 22: TAIL };
for (let m = 23; m <= 38; m++) MAT[m] = HEAD;
MAT[38] = GLASS; // mirror glass
const DROP_MAT = new Set([13, 14, 34, 41, 43, 45, 46, 47, 48]); // clear lenses and stickers
const DROP_PRIM = new Set([57, 84]);                             // sunroof glass and frame; 420+ are the licence plates
const read = (i, n) => {
  const a = j.accessors[i], v = j.bufferViews[a.bufferView], o = (v.byteOffset || 0) + (a.byteOffset || 0), T = { 5126: Float32Array, 5123: Uint16Array, 5125: Uint32Array }[a.componentType];
  if (v.byteStride && v.byteStride !== n * T.BYTES_PER_ELEMENT) throw new Error('interleaved source');
  return new T(bin.buffer.slice(bin.byteOffset + o, bin.byteOffset + o + a.count * n * T.BYTES_PER_ELEMENT));
};
// Positions are stored y up while normals (and accessor min/max) are z up: bring positions to z up.
const vec = i => { const v = read(i, 3); for (let q = 0; q < v.length; q += 3) { const y = v[q + 1]; v[q + 1] = -v[q + 2]; v[q + 2] = y; } return v; };
// Normals are z up in some primitives and y up in others: keep whichever agrees with the triangles.
const normals = (i, P, I) => {
  const raw = read(i, 3), alt = vec(i), score = [0, 0];
  for (let t = 0; t < I.length; t += 3) {
    const [a, b, c] = [I[t] * 3, I[t + 1] * 3, I[t + 2] * 3], u = [0, 1, 2].map(q => P[b + q] - P[a + q]), w = [0, 1, 2].map(q => P[c + q] - P[a + q]);
    const g = [u[1] * w[2] - u[2] * w[1], u[2] * w[0] - u[0] * w[2], u[0] * w[1] - u[1] * w[0]];
    [raw, alt].forEach((n, k) => { score[k] += Math.abs(g[0] * n[a] + g[1] * n[a + 1] + g[2] * n[a + 2]); });
  }
  return score[0] >= score[1] ? raw : alt;
};
// The wheels' own normals point the wrong way, which made the wheel flash as it turned: work them out from the shape.
const fromShape = (P, I) => {
  const n = new Float32Array(P.length);
  for (let t = 0; t < I.length; t += 3) {
    const v = [I[t] * 3, I[t + 1] * 3, I[t + 2] * 3], u = [0, 1, 2].map(q => P[v[1] + q] - P[v[0] + q]), w = [0, 1, 2].map(q => P[v[2] + q] - P[v[0] + q]);
    const g = [u[1] * w[2] - u[2] * w[1], u[2] * w[0] - u[0] * w[2], u[0] * w[1] - u[1] * w[0]];
    for (const i of v) for (let q = 0; q < 3; q++) n[i + q] += g[q];
  }
  for (let i = 0; i < n.length; i += 3) { const l = Math.hypot(n[i], n[i + 1], n[i + 2]) || 1; for (let q = 0; q < 3; q++) n[i + q] /= l; }
  return n;
};
const out = { car: { v: [], i: [], n: 0 }, wheel: { v: [], i: [], n: 0 } };
// Source panels are duplicated back to back; one copy is enough because the shader faces normals to the eye.
// Vertex clustering; the key includes the normal so creases survive. cell 0 only welds.
function emit(dst, P, N, I, mat, cell, map) {
  const c = cell || 1e-4, key = new Map(), acc = [], id = new Uint32Array(P.length / 3), pid = new Uint32Array(P.length / 3), pkey = new Map();
  for (let i = 0; i < id.length; i++) {
    const p = P.subarray(i * 3, i * 3 + 3), n = N.subarray(i * 3, i * 3 + 3), k = [...p].map(v => Math.round(v * S / c)).join() + '|' + [...n].map(v => Math.round(v * (cell ? 1.4 : 8))).join();
    const pk = k.split('|')[0]; let w = pkey.get(pk); if (w === undefined) pkey.set(pk, w = pkey.size); pid[i] = w;
    let e = key.get(k); if (e === undefined) { key.set(k, e = acc.length); acc.push([0, 0, 0, 0, 0, 0, 0]); }
    const a = acc[e]; for (let q = 0; q < 3; q++) { a[q] += p[q]; a[3 + q] += n[q]; } a[6]++; id[i] = e;
  }
  const used = new Map(), seen = new Set();
  for (let t = 0; t < I.length; t += 3) {
    const [a, b, d] = [id[I[t]], id[I[t + 1]], id[I[t + 2]]]; const w = [pid[I[t]], pid[I[t + 1]], pid[I[t + 2]]]; if (w[0] === w[1] || w[1] === w[2] || w[0] === w[2]) continue;
    const s = w.sort((x, y) => x - y).join(); if (seen.has(s)) continue; seen.add(s);
    for (const e of [a, b, d]) {
      if (!used.has(e)) {
        const q = acc[e], l = Math.hypot(q[3], q[4], q[5]) || 1; used.set(e, dst.n++);
        dst.v.push(...map(q[0] / q[6], q[1] / q[6], q[2] / q[6]), -q[4] / l, q[3] / l, q[5] / l, mat, -1, 1, 1);
      }
      dst.i.push(used.get(e));
    }
  }
}
const toCar = (x, y, z) => [-(y - CY) * S, (x - CX) * S, z * S];
const WC = [29.5, -49.39, 12.82], toWheel = (x, y, z) => [-(y - WC[1]) * S, (x - WC[0]) * S, (z - WC[2]) * S];
const stats = {}; let k = -1;
for (const m of j.meshes) for (const p of m.primitives) {
  k++; const isWheel = [1, 3, 4, 5].includes(p.material) && (k < 51 || (k >= 137 && k <= 153));
  if (DROP_MAT.has(p.material) || DROP_PRIM.has(k) || k >= 420 || (isWheel && k < 137)) continue;
  let mat = MAT[p.material]; if (mat === undefined) throw new Error('material ' + p.material);
  if (isWheel && mat === CHROME) mat = RIM;
  const P = vec(p.attributes.POSITION), I = read(p.indices, 1), N = isWheel ? fromShape(P, I) : normals(p.attributes.NORMAL, P, I), d = isWheel ? out.wheel : out.car, b0 = d.i.length;
  const cell = mat === TIRE ? .006 : isWheel ? .003 : mat === BODY ? 0 : .003;
  emit(d, P, N, I, mat, cell, isWheel ? toWheel : toCar);
  stats[p.material] = (stats[p.material] || 0) + (d.i.length - b0) / 3;
}
if (fs.existsSync(new URL('roof.mjs', import.meta.url))) (await import('./roof.mjs')).default(out.car, BODY);
const { car, wheel } = out;
if (car.v.some(v => !Number.isFinite(v))) throw new Error('NaN in mesh');
fs.writeFileSync(new URL('../app/src/main/assets/car.bin', import.meta.url), Buffer.concat([new Uint32Array([car.n, car.i.length, wheel.n, wheel.i.length]), new Float32Array(car.v), new Uint32Array(car.i), new Float32Array(wheel.v), new Uint32Array(wheel.i)].map(a => Buffer.from(a.buffer))));
console.log('car', car.n, 'verts', car.i.length / 3, 'tris | wheel', wheel.n, wheel.i.length / 3, JSON.stringify(stats));

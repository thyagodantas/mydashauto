// Replaces the sunroof opening with a painted panel fitted to the surrounding roof skin.
export const HOLE = { x0: -.985, x1: .225, y: .425 }; // metres, car axes; slightly larger than the frame
export default function (car, BODY) {
  const V = car.v, inHole = (x, y, m = 0) => x > HOLE.x0 - m && x < HOLE.x1 + m && Math.abs(y) < HOLE.y + m;
  const basis = (x, y) => { const u = (x + .38) / .8, v = y * y / .2; return [1, u, u * u, u ** 3, u ** 4, v, v * u, v * v, v * u * u]; };
  const n = 9, A = Array.from({ length: n }, () => Array(n + 1).fill(0)), pts = [];
  // Sample the outer skin in a ring around the opening with vertical rays (panels are too coarse to use vertices).
  const tris = [];
  for (let t = 0; t < car.i.length; t += 3) {
    const q = [0, 1, 2].map(k => { const e = car.i[t + k] * 10; return [V[e], V[e + 1], V[e + 2]]; });
    if (V[car.i[t] * 10 + 6] === BODY && q.every(p => p[2] > 1.42) && q.some(p => inHole(p[0], p[1], .3))) tris.push(q);
  }
  const top = (x, y) => {
    let best = -1;
    for (const [a, b, c] of tris) {
      const d = (b[1] - c[1]) * (a[0] - c[0]) + (c[0] - b[0]) * (a[1] - c[1]); if (Math.abs(d) < 1e-12) continue;
      const u = ((b[1] - c[1]) * (x - c[0]) + (c[0] - b[0]) * (y - c[1])) / d, v = ((c[1] - a[1]) * (x - c[0]) + (a[0] - c[0]) * (y - c[1])) / d;
      if (u >= 0 && v >= 0 && u + v <= 1) best = Math.max(best, u * a[2] + v * b[2] + (1 - u - v) * c[2]);
    }
    return best;
  };
  for (let x = HOLE.x0 - .08; x <= HOLE.x1 + .06; x += .013) for (let y = 0; y <= HOLE.y + .03; y += .011) {
    if (inHole(x, y)) continue; const z = top(x, y); if (z > 0) pts.push([x, y, z]);
  }
  let keep = pts, c;
  for (let pass = 0; pass < 4; pass++) { // drop inner-skin outliers between passes
    A.forEach(r => r.fill(0));
    for (const [x, y, z] of keep) { const b = basis(x, y); for (let r = 0; r < n; r++) { for (let q = 0; q < n; q++) A[r][q] += b[r] * b[q]; A[r][r] += 1e-7; A[r][n] += b[r] * z; } }
    for (let i = 0; i < n; i++) { let p = i; for (let r = i; r < n; r++) if (Math.abs(A[r][i]) > Math.abs(A[p][i])) p = r; [A[i], A[p]] = [A[p], A[i]]; for (let r = 0; r < n; r++) if (r !== i) { const f = A[r][i] / A[i][i]; for (let q = i; q <= n; q++) A[r][q] -= f * A[i][q]; } }
    c = A.map((r, i) => r[n] / r[i]);
    const H = (x, y) => basis(x, y).reduce((s, b, i) => s + b * c[i], 0), tol = [.02, .008, .004, 0][pass];
    if (tol) keep = pts.filter(([x, y, z]) => Math.abs(z - H(x, y)) < tol);
    else console.log('roof fit: points', keep.length, 'of', pts.length, 'max error mm', (Math.max(...keep.map(([x, y, z]) => Math.abs(z - H(x, y)))) * 1000).toFixed(2));
  }
  const H = (x, y) => basis(x, y).reduce((s, b, i) => s + b * c[i], 0);
  // Remove everything of the old opening: any triangle fully inside, near the roof.
  const I = []; let removed = 0;
  for (let t = 0; t < car.i.length; t += 3) {
    const tri = car.i.slice(t, t + 3); // slice keeps this a plain array
    if (tri.every(e => inHole(V[e * 10], V[e * 10 + 1]) && V[e * 10 + 2] > 1.40)) { removed++; continue; } I.push(...tri);
  }
  const N = 64, M = 40, base = car.n, over = .012;
  for (let i = 0; i <= N; i++) for (let k = 0; k <= M; k++) {
    const x = HOLE.x0 - over + (HOLE.x1 - HOLE.x0 + 2 * over) * i / N, y = (HOLE.y + over) * (2 * k / M - 1), e = .002;
    const gx = (H(x + e, y) - H(x - e, y)) / (2 * e), gy = (H(x, y + e) - H(x, y - e)) / (2 * e), l = Math.hypot(gx, gy, 1);
    V.push(x, y, H(x, y) - .0006, -gx / l, -gy / l, 1 / l, BODY, -1, 1, 1); car.n++;
  }
  for (let i = 0; i < N; i++) for (let k = 0; k < M; k++) { const a = base + i * (M + 1) + k, b = a + M + 1; I.push(a, b, b + 1, a, b + 1, a + 1); }
  car.i = I; console.log('sunroof: removed', removed, 'tris');
}

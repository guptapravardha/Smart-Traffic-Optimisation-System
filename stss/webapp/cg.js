/* ===== COMPUTER GRAPHICS: our own software rasteriser =====
   Everything in the junction picture is drawn pixel by pixel with these algorithms:
   Bresenham line, midpoint circle, scan-line polygon fill, 3x3 transformation matrices. */
class Raster {
  constructor(w, h) { this.w = w; this.h = h; this.img = new ImageData(w, h); this.d = this.img.data; }
  clear(c) { const d = this.d; for (let i = 0; i < d.length; i += 4) { d[i] = c[0]; d[i + 1] = c[1]; d[i + 2] = c[2]; d[i + 3] = 255; } }
  put(x, y, c) { x |= 0; y |= 0; if (x < 0 || y < 0 || x >= this.w || y >= this.h) return; const i = (y * this.w + x) * 4; this.d[i] = c[0]; this.d[i + 1] = c[1]; this.d[i + 2] = c[2]; }
  // Bresenham line (integer only). dash = [on, off] pixels, optional.
  line(x0, y0, x1, y1, c, dash) {
    x0 = Math.round(x0); y0 = Math.round(y0); x1 = Math.round(x1); y1 = Math.round(y1);
    const dx = Math.abs(x1 - x0), dy = Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1;
    let err = dx - dy, n = 0;
    for (;;) {
      if (!dash || (n % (dash[0] + dash[1])) < dash[0]) this.put(x0, y0, c);
      n++; if (x0 === x1 && y0 === y1) break;
      const e2 = 2 * err; if (e2 > -dy) { err -= dy; x0 += sx; } if (e2 < dx) { err += dx; y0 += sy; }
    }
  }
  // Midpoint circle algorithm, filled with horizontal spans
  disc(cx, cy, r, c) {
    let x = 0, y = Math.round(r), p = 1 - y;
    const span = (xa, xb, yy) => { for (let i = xa; i <= xb; i++) this.put(i, yy, c); };
    while (x <= y) {
      span(cx - x, cx + x, cy + y); span(cx - x, cx + x, cy - y); span(cx - y, cx + y, cy + x); span(cx - y, cx + y, cy - x);
      x++; if (p < 0) p += 2 * x + 1; else { y--; p += 2 * (x - y) + 1; }
    }
  }
  // Scan-line polygon fill (even-odd rule). pts = [[x,y],...]
  poly(pts, c) {
    let minY = Infinity, maxY = -Infinity; for (const p of pts) { minY = Math.min(minY, p[1]); maxY = Math.max(maxY, p[1]); }
    minY = Math.max(0, Math.floor(minY)); maxY = Math.min(this.h - 1, Math.ceil(maxY));
    for (let y = minY; y <= maxY; y++) {
      const xs = [];
      for (let i = 0; i < pts.length; i++) {
        const a = pts[i], b = pts[(i + 1) % pts.length];
        if ((a[1] <= y && b[1] > y) || (b[1] <= y && a[1] > y)) xs.push(a[0] + (y - a[1]) * (b[0] - a[0]) / (b[1] - a[1]));
      }
      xs.sort((p, q) => p - q);
      for (let i = 0; i + 1 < xs.length; i += 2) for (let x = Math.ceil(xs[i]); x <= xs[i + 1]; x++) this.put(x, y, c);
    }
  }
  rect(x, y, w, h, c) { this.poly([[x, y], [x + w, y], [x + w, y + h], [x, y + h]], c); }
}
// 3x3 matrices for 2D transformations (homogeneous coordinates)
const M = {
  mul(a, b) { const r = []; for (let i = 0; i < 3; i++) for (let j = 0; j < 3; j++) r[i * 3 + j] = a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j]; return r; },
  T(tx, ty) { return [1, 0, tx, 0, 1, ty, 0, 0, 1]; },
  R(a) { const c = Math.cos(a), s = Math.sin(a); return [c, -s, 0, s, c, 0, 0, 0, 1]; },
  S(sx, sy) { return [sx, 0, 0, 0, sy, 0, 0, 0, 1]; },
  apply(m, p) { return [m[0] * p[0] + m[1] * p[1] + m[2], m[3] * p[0] + m[4] * p[1] + m[5]]; }
};
// ---- junction picture ----
const K = 4, SIZE = 600;               // 4 pixels per metre, 150 m x 150 m
const COL = { ground: [26, 28, 30], walk: [48, 51, 55], road: [70, 73, 78], box: [64, 67, 72], paint: [240, 240, 232], dark: [30, 34, 40] };
const CARCOL = [[218, 218, 210], [190, 192, 196], [200, 180, 140], [170, 165, 155], [210, 120, 90], [150, 160, 150]];
let raster = null, junctionStatic = null;
function buildStatic() {
  const r = new Raster(SIZE, SIZE); r.clear(COL.ground);
  const k = K;
  for (const [bx, by] of [[4, 4], [88, 4], [4, 88], [88, 88]]) { r.rect(bx * k, by * k, 58 * k, 58 * k, [37, 39, 43]); r.rect((bx + 4) * k, (by + 4) * k, 50 * k, 50 * k, [32, 34, 37]); r.line(bx * k, by * k, (bx + 58) * k, by * k, [62, 65, 70]); r.line(bx * k, (by + 58) * k, (bx + 58) * k, (by + 58) * k, [62, 65, 70]); r.line(bx * k, by * k, bx * k, (by + 58) * k, [62, 65, 70]); r.line((bx + 58) * k, by * k, (bx + 58) * k, (by + 58) * k, [62, 65, 70]); }
  r.rect(0, 66.5 * k, SIZE, 17 * k, COL.walk); r.rect(66.5 * k, 0, 17 * k, SIZE, COL.walk);   // pavements
  r.rect(0, 71 * k, SIZE, 8 * k, COL.road); r.rect(71 * k, 0, 8 * k, SIZE, COL.road);        // roads
  r.rect(71 * k, 71 * k, 8 * k, 8 * k, COL.box);
  for (const e of [71, 79]) {                                                                  // edge lines (Bresenham)
    r.line(0, e * k, 71 * k, e * k, COL.paint); r.line(79 * k, e * k, SIZE, e * k, COL.paint);
    r.line(e * k, 0, e * k, 71 * k, COL.paint); r.line(e * k, 79 * k, e * k, SIZE, COL.paint);
  }
  r.line(0, 75 * k, 66 * k, 75 * k, COL.paint, [10, 10]); r.line(84 * k, 75 * k, SIZE, 75 * k, COL.paint, [10, 10]);   // dashed centre lines
  r.line(75 * k, 0, 75 * k, 66 * k, COL.paint, [10, 10]); r.line(75 * k, 84 * k, 75 * k, SIZE, COL.paint, [10, 10]);
  r.rect(75 * k, 68.7 * k, 4 * k, 2, COL.paint); r.rect(80.8 * k, 75 * k, 2, 4 * k, COL.paint);   // stop lines
  r.rect(71 * k, 80.8 * k, 4 * k, 2, COL.paint); r.rect(68.7 * k, 71 * k, 2, 4 * k, COL.paint);
  for (let i = 0; i < 8; i++) {                                                                 // zebra crossings
    const o = (71 + 0.25 + i) * k; r.rect(o, 69.5 * k, 2, 5, COL.paint); r.rect(o, 79.3 * k, 2, 5, COL.paint);
    r.rect(69.5 * k, o, 5, 2, COL.paint); r.rect(79.3 * k, o, 5, 2, COL.paint);
  }
  return r;
}
// where a vehicle is: road 0=N (comes from top), 1=E (from right), 2=S (from bottom), 3=W (from left). Left-hand traffic.
function vehicleCentre(road, pos) {
  switch (road) { case 0: return [77, pos, Math.PI / 2]; case 1: return [150 - pos, 77, Math.PI]; case 2: return [73, 150 - pos, -Math.PI / 2]; default: return [pos, 73, 0]; }
}
function drawVehicle(r, v, pos) {
  const [id, road, type, , speed, len] = v, w = { car: 1.9, bike: 0.8, bus: 2.5, truck: 2.4 }[type];
  const [cx, cy, ang] = vehicleCentre(road, pos - len / 2);
  const m = M.mul(M.T(cx * K, cy * K), M.mul(M.R(ang), M.S(K, K)));      // scale -> rotate -> translate
  const P = pts => pts.map(p => M.apply(m, p));
  const hl = len / 2, hw = w / 2;
  let body = CARCOL[id % 6]; if (type === 'bus') body = [235, 160, 40]; if (type === 'truck') body = [140, 150, 160]; if (type === 'bike') body = [225, 210, 90];
  r.poly(P([[-hl, -hw], [hl, -hw], [hl, hw], [-hl, hw]]), body);
  if (type === 'car') r.poly(P([[-0.3, -hw + 0.25], [1.0, -hw + 0.25], [1.0, hw - 0.25], [-0.3, hw - 0.25]]), COL.dark);
  if (type === 'bus') for (let i = 0; i < 5; i++) r.poly(P([[-hl + 0.8 + i * 1.9, -hw + 0.3], [-hl + 2.2 + i * 1.9, -hw + 0.3], [-hl + 2.2 + i * 1.9, hw - 0.3], [-hl + 0.8 + i * 1.9, hw - 0.3]]), COL.dark);
  if (type === 'truck') r.poly(P([[hl - 2.2, -hw], [hl, -hw], [hl, hw], [hl - 2.2, hw]]), [215, 215, 205]);
  if (speed < 1.2) { r.poly(P([[-hl - 0.1, -hw + 0.1], [-hl + 0.3, -hw + 0.1], [-hl + 0.3, -hw + 0.5], [-hl - 0.1, -hw + 0.5]]), [255, 40, 40]); r.poly(P([[-hl - 0.1, hw - 0.5], [-hl + 0.3, hw - 0.5], [-hl + 0.3, hw - 0.1], [-hl - 0.1, hw - 0.1]]), [255, 40, 40]); }
}
const HEAD = [[81.6, 66], [84, 81.2], [68.4, 84], [66, 68.4]];   // signal head position for N,E,S,W (metres)
function drawLights(r, st) {
  for (let i = 0; i < 4; i++) {
    const [hx, hy] = HEAD[i], ang = vehicleCentre(i, 0)[2];
    const m = M.mul(M.T(hx * K, hy * K), M.mul(M.R(ang), M.S(K, K)));
    r.poly([[-2.2, -0.8], [2.2, -0.8], [2.2, 0.8], [-2.2, 0.8]].map(p => M.apply(m, p)), [8, 8, 9]);
    const names = ['RED', 'YELLOW', 'GREEN'], cols = [[229, 56, 59], [255, 176, 0], [47, 191, 113]];
    for (let j = 0; j < 3; j++) {
      const [px, py] = M.apply(m, [-1.4 + j * 1.4, 0]); const on = st.signals[i] === names[j];
      if (on) r.disc(px | 0, py | 0, 6, cols[j].map(c => c * 0.4 | 0));        // glow
      r.disc(px | 0, py | 0, 4, on ? cols[j] : [42, 43, 46]);                     // lamp (midpoint circle)
    }
  }
}
let lastRecv = 0;
function renderJunction(cv, st) {
  if (!st) return;
  if (!raster) { raster = new Raster(SIZE, SIZE); junctionStatic = buildStatic(); }
  raster.d.set(junctionStatic.d);
  const dt = Math.min(0.25, (performance.now() - lastRecv) / 1000) * (st.running ? st.speed : 0);
  for (const v of st.veh) { let pos = v[3] + v[4] * dt; if (v[3] < 69) pos = Math.min(pos, 69); drawVehicle(raster, v, pos); }
  drawLights(raster, st);
  const ctx = cv.getContext('2d'); ctx.putImageData(raster.img, 0, 0);
  ctx.font = 'bold 14px Bahnschrift,Segoe UI,Arial'; ctx.textAlign = 'center';
  const lab = [[300, 18], [575, 300], [300, 585], [28, 300]], nm = ['NORTH', 'EAST', 'SOUTH', 'WEST'];
  for (let i = 0; i < 4; i++) {
    ctx.fillStyle = '#0b6b3a'; ctx.strokeStyle = '#fff'; ctx.lineWidth = 2; const w = 70;
    ctx.fillRect(lab[i][0] - w / 2, lab[i][1] - 14, w, 30); ctx.strokeRect(lab[i][0] - w / 2, lab[i][1] - 14, w, 30);
    ctx.fillStyle = '#fff'; ctx.fillText(nm[i], lab[i][0], lab[i][1] - 1); ctx.font = '12px Consolas'; ctx.fillText(st.queue[i] + ' waiting', lab[i][0], lab[i][1] + 12); ctx.font = 'bold 14px Bahnschrift,Segoe UI,Arial';
    if ((st.signals[i] === 'GREEN' || st.signals[i] === 'YELLOW')) { ctx.fillStyle = st.signals[i] === 'GREEN' ? '#2fbf71' : '#ffb000'; ctx.font = 'bold 20px Consolas'; const p = [[355, 262], [338, 352], [248, 340], [262, 248]][i]; ctx.fillText(Math.ceil(st.remaining), p[0], p[1]); ctx.font = 'bold 14px Bahnschrift,Segoe UI,Arial'; }
  }
}

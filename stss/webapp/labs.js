/* Computer Graphics lab: step-by-step working of the algorithms (grid squares = pixels) */
function grid(cv, n) { const c = cv.getContext('2d'), s = cv.width / n; c.fillStyle = '#101112'; c.fillRect(0, 0, cv.width, cv.height); c.strokeStyle = '#2b2e32'; c.lineWidth = 1; for (let i = 0; i <= n; i++) { c.beginPath(); c.moveTo(i * s, 0); c.lineTo(i * s, cv.height); c.stroke(); c.beginPath(); c.moveTo(0, i * s); c.lineTo(cv.width, i * s); c.stroke(); } return [c, s]; }
let curN = 30;
function px(c, s, x, y, col) { c.fillStyle = col || '#ffc20e'; c.fillRect(x * s + 1, (curN - 1 - y) * s + 1, s - 1, s - 1); }
const $g = id => document.getElementById(id), val = id => +$g(id).value;
function sl(id, f) { $g(id).oninput = () => { $g(id + 'v') && ($g(id + 'v').textContent = $g(id).value); f(); }; $g(id + 'v') && ($g(id + 'v').textContent = $g(id).value); }
// ---- Bresenham (textbook, slope 0..1 shown with decision parameter) ----
function drawLine() {
  const N = 30, [c, s] = grid($g('cgLine'), N); curN = N;
  let x0 = val('bx1'), y0 = val('by1'), x1 = val('bx2'), y1 = val('by2'); if (x0 > x1) { [x0, x1] = [x1, x0];[y0, y1] = [y1, y0]; }
  const dx = x1 - x0, dy = Math.abs(y1 - y0), sy = y1 >= y0 ? 1 : -1, steep = dy > dx; let lines = [];
  if (!steep) {
    let p = 2 * dy - dx, x = x0, y = y0; lines.push('dx=' + dx + ' dy=' + dy + '   p0 = 2dy - dx = ' + p); lines.push('  x   y    p');
    for (; x <= x1; x++) { px(c, s, x, y); lines.push(String(x).padStart(3) + String(y).padStart(4) + String(p).padStart(6)); if (p < 0) p += 2 * dy; else { y += sy; p += 2 * (dy - dx); } }
    $g('brFormula').innerHTML = 'p0 = 2dy - dx = ' + (2 * dy - dx) + ' &nbsp; if p &lt; 0: next (x+1, y), p += 2dy &nbsp; else next (x+1, y+1), p += 2(dy-dx)';
  } else { // steep line: swap roles of x and y
    let p = 2 * dx - dy, x = x0, y = Math.min(y0, y1), yEnd = Math.max(y0, y1), xs = y1 >= y0 ? 1 : -1; if (y1 < y0) x = x1;
    lines.push('steep line (dy > dx): x and y roles are swapped, p0 = 2dx - dy = ' + p); lines.push('  x   y    p');
    for (; y <= yEnd; y++) { px(c, s, x, y); lines.push(String(x).padStart(3) + String(y).padStart(4) + String(p).padStart(6)); if (p < 0) p += 2 * dx; else { x += (y1 >= y0 ? 1 : -1); p += 2 * (dx - dy); } }
    $g('brFormula').innerHTML = 'steep line: p0 = 2dx - dy = ' + (2 * dx - dy);
  }
  $g('brTable').textContent = lines.join('\n');
}
// ---- Midpoint circle ----
function drawCircle() {
  const N = 31, [c, s] = grid($g('cgCircle'), N); curN = N; const r = val('cr'), cx = 15, cy = 15; let x = 0, y = r, p = 1 - r, t = ['r=' + r + '  p0 = 1 - r = ' + p, '  x   y    p'];
  while (x <= y) {
    t.push(String(x).padStart(3) + String(y).padStart(4) + String(p).padStart(6));
    [[x, y], [y, x], [-x, y], [-y, x], [x, -y], [y, -x], [-x, -y], [-y, -x]].forEach(q => px(c, s, cx + q[0], cy + q[1], '#2fbf71'));
    x++; if (p < 0) p += 2 * x + 1; else { y--; p += 2 * (x - y) + 1; }
  }
  $g('ciFormula').innerHTML = 'p0 = 1 - r. &nbsp; if p &lt; 0: p += 2x + 3 &nbsp; else y--, p += 2(x - y) + 5 &nbsp; (8-way symmetry plots 8 points per step)'; $g('ciTable').textContent = t.join('\n');
}
// ---- Transformation ----
function drawTr() {
  const cv = $g('cgTr'), c = cv.getContext('2d'); c.fillStyle = '#101112'; c.fillRect(0, 0, cv.width, cv.height);
  const ox = 210, oy = 160, u = 18; c.strokeStyle = '#3b3e43'; c.beginPath(); c.moveTo(0, oy); c.lineTo(cv.width, oy); c.moveTo(ox, 0); c.lineTo(ox, cv.height); c.stroke();
  const car = [[-2, -1], [2, -1], [2, 1], [-2, 1]], draw = (pts, col) => { c.strokeStyle = col; c.lineWidth = 2.5; c.beginPath(); pts.forEach((p, i) => i ? c.lineTo(ox + p[0] * u, oy - p[1] * u) : c.moveTo(ox + p[0] * u, oy - p[1] * u)); c.closePath(); c.stroke(); };
  const a = val('ta') * Math.PI / 180, sc = val('ts') / 10, m = M.mul(M.T(val('ttx'), val('tty')), M.mul(M.R(a), M.S(sc, sc)));
  draw(car, '#777'); draw(car.map(p => M.apply(m, p)), '#ffc20e');
  const f = v => v.toFixed(2).padStart(7); $g('trMat').textContent = 'M = T x R x S\n[' + f(m[0]) + f(m[1]) + f(m[2]) + ' ]\n[' + f(m[3]) + f(m[4]) + f(m[5]) + ' ]\n[' + f(m[6]) + f(m[7]) + f(m[8]) + ' ]\ngrey = original car, yellow = transformed car';
}
// ---- Cohen-Sutherland ----
function code4(x, y, w) { return (y > w.t ? 8 : 0) | (y < w.b ? 4 : 0) | (x > w.r ? 2 : 0) | (x < w.l ? 1 : 0); }
function drawClip() {
  const cv = $g('cgClip'), c = cv.getContext('2d'), u = 10, w = { l: 10, r: 30, b: 8, t: 22 }; c.fillStyle = '#101112'; c.fillRect(0, 0, cv.width, cv.height);
  const X = x => x * u + 10, Y = y => cv.height - 10 - y * u; c.strokeStyle = '#2fbf71'; c.lineWidth = 2; c.strokeRect(X(w.l), Y(w.t), (w.r - w.l) * u, (w.t - w.b) * u);
  let x0 = val('kx1'), y0 = val('ky1'), x1 = val('kx2'), y1 = val('ky2'); const ox0 = x0, oy0 = y0, ox1 = x1, oy1 = y1; let c0 = code4(x0, y0, w), c1 = code4(x1, y1, w), acc = false, info = ['outcode P1 = ' + c0.toString(2).padStart(4, '0') + '   outcode P2 = ' + c1.toString(2).padStart(4, '0')];
  c.strokeStyle = '#666'; c.setLineDash([5, 4]); c.beginPath(); c.moveTo(X(ox0), Y(oy0)); c.lineTo(X(ox1), Y(oy1)); c.stroke(); c.setLineDash([]);
  for (let i = 0; i < 6; i++) {
    if (!(c0 | c1)) { acc = true; info.push('both codes 0000 -> trivially ACCEPT'); break; }
    if (c0 & c1) { info.push('codes AND != 0 -> trivially REJECT (line fully outside)'); break; }
    const co = c0 || c1; let x, y;
    if (co & 8) { x = x0 + (x1 - x0) * (w.t - y0) / (y1 - y0); y = w.t; } else if (co & 4) { x = x0 + (x1 - x0) * (w.b - y0) / (y1 - y0); y = w.b; }
    else if (co & 2) { y = y0 + (y1 - y0) * (w.r - x0) / (x1 - x0); x = w.r; } else { y = y0 + (y1 - y0) * (w.l - x0) / (x1 - x0); x = w.l; }
    if (co === c0) { x0 = x; y0 = y; c0 = code4(x0, y0, w); } else { x1 = x; y1 = y; c1 = code4(x1, y1, w); } info.push('clip at an edge -> new point (' + x.toFixed(1) + ', ' + y.toFixed(1) + ')');
  }
  if (acc) { c.strokeStyle = '#ffc20e'; c.lineWidth = 4; c.beginPath(); c.moveTo(X(x0), Y(y0)); c.lineTo(X(x1), Y(y1)); c.stroke(); }
  $g('clInfo').textContent = info.join('\n') + '\ngreen box = window, grey dashed = original, yellow = visible part';
}
function labsRedraw() { drawLine(); drawCircle(); drawTr(); drawClip(); }
['bx1', 'by1', 'bx2', 'by2'].forEach(i => sl(i, drawLine)); sl('cr', drawCircle); ['ttx', 'tty', 'ta', 'ts'].forEach(i => sl(i, drawTr)); ['kx1', 'ky1', 'kx2', 'ky2'].forEach(i => sl(i, drawClip));
labsRedraw();

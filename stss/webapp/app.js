const $ = id => document.getElementById(id);
const NAMES = ['North', 'East', 'South', 'West'], D = ['N', 'E', 'S', 'W'];
let S = null, cur = 'control', lastDom = 0;
async function api(path, opt) {
  let r; try { r = await fetch(path, opt); } catch (e) { throw new Error('Cannot reach the server. Is the black window (run.bat) still open?'); }
  const txt = await r.text(); let j = null; try { j = JSON.parse(txt); } catch (e) { }
  if (!r.ok) throw new Error(j && j.error ? j.error : 'Server error ' + r.status);
  return j;
}
const post = (path, o) => api(path, { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: new URLSearchParams(o || {}) });
let tt; function toast(m, ok) { const t = $('toast'); t.textContent = m; t.className = 'toast show' + (ok ? ' ok' : ''); clearTimeout(tt); tt = setTimeout(() => t.className = 'toast', ok ? 2500 : 6000); }
const guard = f => async (...a) => { try { await f(...a); } catch (e) { toast(e.message); } };
// ---------- tabs ----------
document.querySelectorAll('#tabs button').forEach(b => b.onclick = () => {
  cur = b.dataset.p; document.querySelectorAll('.page').forEach(p => p.classList.toggle('on', p.id === 'p-' + cur));
  document.querySelectorAll('#tabs button').forEach(x => x.classList.toggle('on', x === b)); location.hash = cur;
  if (cur === 'ada') loadBench(); if (cur === 'mcu') loadCode(); if (cur === 'cg') labsRedraw && labsRedraw();
});
// ---------- simple charts (our own drawing code) ----------
function chart(cv, o) {  // o: {labels, series:[{name,color,data}], type:'line'|'bar', logY}
  const c = cv.getContext('2d'), W = cv.width, H = cv.height, L = 52, B = 32, T = 14, R = 12;
  c.clearRect(0, 0, W, H); c.fillStyle = '#101112'; c.fillRect(0, 0, W, H);
  let max = 0; o.series.forEach(s => s.data.forEach(v => max = Math.max(max, v))); max = max || 1;
  c.strokeStyle = '#3b3e43'; c.fillStyle = '#a3a5a8'; c.font = '12px Consolas'; c.textAlign = 'right';
  for (let i = 0; i <= 4; i++) { const y = T + (H - T - B) * (1 - i / 4); c.beginPath(); c.moveTo(L, y); c.lineTo(W - R, y); c.stroke(); c.fillText(Math.round(max * i / 4), L - 6, y + 4); }
  const n = o.labels.length, pw = (W - L - R) / n; c.textAlign = 'center';
  o.labels.forEach((l, i) => { if (n <= 14 || i % Math.ceil(n / 12) === 0) c.fillText(l, L + pw * (i + 0.5), H - 12); });
  o.series.forEach((s, si) => {
    c.strokeStyle = c.fillStyle = s.color; c.lineWidth = 2.5;
    if (o.type === 'bar') { const bw = pw / (o.series.length + 1); s.data.forEach((v, i) => { const h = (H - T - B) * v / max; c.fillRect(L + pw * i + bw * (si + 0.5), H - B - h, bw, h); }); }
    else { c.beginPath(); s.data.forEach((v, i) => { const x = L + pw * (i + 0.5), y = H - B - (H - T - B) * v / max; i ? c.lineTo(x, y) : c.moveTo(x, y); }); c.stroke(); }
  });
  c.textAlign = 'left'; o.series.forEach((s, i) => { c.fillStyle = s.color; c.fillRect(L + 8 + i * 150, T + 4, 12, 12); c.fillStyle = '#f3f3f0'; c.fillText(s.name, L + 26 + i * 150, T + 15); });
}
// ---------- polling ----------
async function pollState() {
  try { S = await api('/api/state'); lastRecv = performance.now(); } catch (e) { $('status').textContent = 'server not reachable'; $('dot').className = 'dot'; }
  setTimeout(pollState, 100);
}
function setIf(id, v) { const e = $(id); if (e && document.activeElement !== e) e.value = v; }
function updateControl() {
  const s = S, m = s.m; $('dot').className = 'dot ' + (s.running ? 'g' : 'a'); $('status').textContent = s.running ? 'Simulation running' : 'Paused';
  $('ctrlChip').textContent = s.controller === 'adaptive' ? 'ADAPTIVE signal' : 'FIXED-TIME signal';
  const t = Math.floor(s.t); $('clock').textContent = String(Math.floor(t / 60)).padStart(2, '0') + ':' + String(t % 60).padStart(2, '0');
  $('cAdaptive').className = 'btn' + (s.controller === 'adaptive' ? ' on' : ''); $('cFixed').className = 'btn' + (s.controller === 'fixed' ? ' on' : '');
  if (cur !== 'control') return;
  const a = s.active, ph = s.phase;
  $('lr').className = 'r' + (ph === 'ALLRED' ? ' on' : ' on'); // overwritten below
  $('lr').className = 'r' + ((ph === 'ALLRED') ? ' on' : ''); $('ly').className = 'y' + (ph === 'YELLOW' ? ' on' : ''); $('lg').className = 'g' + (ph === 'GREEN' ? ' on' : '');
  $('timer').textContent = Math.ceil(s.remaining); $('phase').textContent = ph === 'ALLRED' ? 'ALL RED' : ph;
  $('who').textContent = ph === 'ALLRED' ? 'All roads stopped - junction clearing' : NAMES[a] + (ph === 'GREEN' ? ' has green (planned ' + s.planned + ' s)' : ' is on yellow');
  $('explain').textContent = s.explain;
  $('kArr').textContent = m.arrived; $('kProc').textContent = m.processed; $('kWait').textContent = m.avgWait;
  $('kSafe').textContent = m.conflicts + m.violations; $('kSafe').style.color = (m.conflicts + m.violations) ? '#e5383b' : '#2fbf71';
  $('log').innerHTML = s.log.map(x => '<div>' + x + '</div>').join('');
  $('speedV').textContent = s.speed + 'x'; if (document.activeElement !== $('scen')) $('scen').value = s.scenario;
  ['minGreen', 'maxGreen', 'yellow', 'allRed', 'fixedGreen', 'maxWait'].forEach(k => setIf('s_' + k, s.set[k]));
  document.querySelectorAll('[data-n]').forEach(b => b.className = 'btn' + (s.requested === D.indexOf(b.dataset.n) ? ' on' : ''));
}
function frame() { if (S && cur === 'control') renderJunction($('junction'), S); requestAnimationFrame(frame); }
setInterval(() => { if (S) updateControl(); }, 250);
// ---------- control room buttons ----------
document.querySelectorAll('[data-a]').forEach(b => b.onclick = guard(() => post('/api/sim', { action: b.dataset.a })));
$('speed').oninput = guard(async e => { await post('/api/sim', { action: 'speed', value: e.target.value }); });
$('cAdaptive').onclick = guard(() => post('/api/sim', { action: 'controller', value: 'adaptive' }));
$('cFixed').onclick = guard(() => post('/api/sim', { action: 'controller', value: 'fixed' }));
$('scen').onchange = guard(() => post('/api/sim', { action: 'scenario', value: $('scen').value }));
$('addBtn').onclick = guard(() => post('/api/sim', { action: 'add', dir: $('addDir').value, n: $('addN').value }));
document.querySelectorAll('[data-n]').forEach(b => b.onclick = guard(async () => { await post('/api/sim', { action: 'request', dir: b.dataset.n }); toast('Request sent. ' + NAMES[D.indexOf(b.dataset.n)] + ' will get green after safe clearance.', true); }));
$('setBtn').onclick = guard(async () => { const o = { action: 'settings' }; ['minGreen', 'maxGreen', 'yellow', 'allRed', 'fixedGreen', 'maxWait'].forEach(k => o[k] = $('s_' + k).value); await post('/api/sim', o); toast('Timings applied (max green is never below min green).', true); });
$('scen').innerHTML = ['balanced|Balanced traffic', 'rush|Rush hour (N-S heavy)', 'busyN|One busy road (North)', 'night|Late night (light)'].map(x => { const [k, l] = x.split('|'); return `<option value="${k}">${l}</option>`; }).join('');
let user = false;
$('loginBtn').onclick = guard(async () => {
  if (user) { await post('/api/logout'); user = false; $('loginBtn').textContent = 'Operator login'; toast('Logged out', true); return; }
  const j = await post('/api/login', { user: 'operator', pass: 'traffic123' }); user = j.ok; $('loginBtn').textContent = 'Operator: logged in (click to log out)'; toast('Logged in as operator', true);
});
// ---------- 02 ADA ----------
async function loadBench() {
  const b = await api('/api/bench');
  chart($('benchChart'), { type: 'line', labels: b.n, series: [{ name: 'Bubble sort O(n^2)', color: '#e5383b', data: b.bubble }, { name: 'Merge sort O(n log n)', color: '#2fbf71', data: b.merge }] });
  const i = b.n.length - 1; $('benchNote').textContent = 'For n = ' + b.n[i] + ' numbers: merge sort used ' + b.merge[i] + ' comparisons, bubble sort used ' + b.bubble[i] + ' (about ' + Math.round(b.bubble[i] / b.merge[i]) + ' times more).';
}
async function pollAda() {
  if (cur === 'ada') try {
    const a = await api('/api/algo'), rank = []; a.order.forEach((r, i) => rank[r] = i + 1);
    $('adaRows').innerHTML = D.map((d, i) => `<tr><td>${NAMES[i]}</td><td class="n">${a.queue[i]}</td><td class="n">${a.idle[i].toFixed(0)}</td><td class="n"><b>${a.score[i].toFixed(1)}</b></td><td>${rank[i] === 1 ? '<b class="hl">1 (best)</b>' : rank[i]}</td></tr>`).join('');
    $('adaExplain').textContent = a.explain; $('adaCmp').textContent = 'Merge sort of the 4 scores used ' + a.comparisons + ' comparisons (n log n = 8 at most).' + (a.kind === 'fixed' ? ' (Fixed-time signal is selected, so the greedy choice is not used - switch to Adaptive in tab 01.)' : '');
  } catch (e) { }
  setTimeout(pollAda, 1000);
}
// ---------- 03 Statistics ----------
async function pollStats() {
  if (cur === 'stats') try {
    const s = await api('/api/stats/live');
    $('stN').textContent = s.n; $('stMean').textContent = s.mean; $('stMed').textContent = s.median; $('stVar').textContent = s.variance; $('stSd').textContent = s.sd; $('stCi').textContent = s.ci;
    chart($('histChart'), { type: 'bar', labels: s.hist.map((v, i) => i < 12 ? i * 5 + '-' + (i * 5 + 4) : '60+'), series: [{ name: 'vehicles', color: '#ffc20e', data: s.hist }] });
    await pollQuart(); await pollCorr();
  } catch (e) { }
  setTimeout(pollStats, 1500);
}
const F2 = v => Number(v).toFixed(2);
function plotFrame(cv) { const c = cv.getContext('2d'); c.clearRect(0, 0, cv.width, cv.height); c.fillStyle = '#101112'; c.fillRect(0, 0, cv.width, cv.height); c.font = '12px Consolas'; return c; }
function boxPlot(cv, q) {
  const c = plotFrame(cv), W = cv.width, H = cv.height, L = 20, R = 20, lo = q.min, hi = q.max, span = (hi - lo) || 1, X = v => L + (W - L - R) * (v - lo) / span, y0 = 50, h = 70;
  c.strokeStyle = '#3b3e43'; c.fillStyle = '#a3a5a8'; c.textAlign = 'center';
  for (let i = 0; i <= 4; i++) { const v = lo + span * i / 4, x = X(v); c.beginPath(); c.moveTo(x, 20); c.lineTo(x, H - 36); c.stroke(); c.fillText(F2(v), x, H - 18); }
  c.fillText('waiting time (s)', W / 2, H - 4);
  c.strokeStyle = '#ffc20e'; c.lineWidth = 2; c.beginPath(); c.moveTo(X(q.min), y0 + h / 2); c.lineTo(X(q.q1), y0 + h / 2); c.moveTo(X(q.q3), y0 + h / 2); c.lineTo(X(q.max), y0 + h / 2);
  c.moveTo(X(q.min), y0 + 15); c.lineTo(X(q.min), y0 + h - 15); c.moveTo(X(q.max), y0 + 15); c.lineTo(X(q.max), y0 + h - 15); c.stroke();
  c.fillStyle = 'rgba(255,194,14,.25)'; c.fillRect(X(q.q1), y0, Math.max(1, X(q.q3) - X(q.q1)), h); c.strokeRect(X(q.q1), y0, Math.max(1, X(q.q3) - X(q.q1)), h);
  c.lineWidth = 3; c.beginPath(); c.moveTo(X(q.q2), y0); c.lineTo(X(q.q2), y0 + h); c.stroke(); c.lineWidth = 1;
  c.fillStyle = '#f3f3f0'; c.textAlign = 'center'; c.fillText('Q1', X(q.q1), y0 - 6); c.fillText('Q2', X(q.q2), y0 - 18); c.fillText('Q3', X(q.q3), y0 - 6);
}
function scatter(cv, pts, a, b) {
  const c = plotFrame(cv), W = cv.width, H = cv.height, L = 52, B = 40, T = 14, R = 14;
  const xs = pts.map(p => p[0]), ys = pts.map(p => p[1]); let x0 = Math.min(...xs), x1 = Math.max(...xs), y0 = Math.min(...ys), y1 = Math.max(...ys);
  const px = (x1 - x0 || 1) * 0.08, py = (y1 - y0 || 1) * 0.08; x0 -= px; x1 += px; y0 = Math.max(0, y0 - py); y1 += py;
  const X = v => L + (W - L - R) * (v - x0) / (x1 - x0), Y = v => H - B - (H - T - B) * (v - y0) / (y1 - y0);
  c.strokeStyle = '#3b3e43'; c.fillStyle = '#a3a5a8'; c.textAlign = 'right';
  for (let i = 0; i <= 4; i++) { const v = y0 + (y1 - y0) * i / 4, y = Y(v); c.beginPath(); c.moveTo(L, y); c.lineTo(W - R, y); c.stroke(); c.fillText(F2(v), L - 6, y + 4); }
  c.textAlign = 'center'; for (let i = 0; i <= 4; i++) { const v = x0 + (x1 - x0) * i / 4; c.fillText(Number(v.toFixed(1)), X(v), H - B + 16); }
  c.fillText('vehicles crossed per 30 s (X)', (L + W - R) / 2, H - 6); c.save(); c.translate(12, (T + H - B) / 2); c.rotate(-Math.PI / 2); c.fillText('average wait, s (Y)', 0, 0); c.restore();
  c.fillStyle = '#ffc20e'; pts.forEach(p => { c.beginPath(); c.arc(X(p[0]), Y(p[1]), 3.5, 0, 7); c.fill(); });
  c.strokeStyle = '#2fbf71'; c.lineWidth = 2.5; c.beginPath(); c.moveTo(X(x0), Y(a + b * x0)); c.lineTo(X(x1), Y(a + b * x1)); c.stroke();
}
const roadName = v => v === 'all' ? 'all roads' : NAMES[+v] + ' road';
async function pollQuart() {
  const q = await api('/api/stats/quartiles?road=' + $('qRoad').value), msg = $('qMsg');
  $('qCount').textContent = 'Observations used: n = ' + q.n + ' vehicles (' + roadName($('qRoad').value) + ')';
  msg.style.display = q.ok ? 'none' : ''; $('qBody').style.display = q.ok ? '' : 'none';
  if (!q.ok) { msg.textContent = 'Insufficient data: ' + q.n + ' vehicle waiting-time observation(s) so far for ' + roadName($('qRoad').value) + '; at least ' + q.need + ' are needed. Start the simulation (Control Room) and let it run - use speed 10x.'; return; }
  const rows = [['Q1 (first quartile)', q.q1], ['Q2 (median)', q.q2], ['Q3 (third quartile)', q.q3], ['P25', q.p25], ['P50', q.p50], ['P75', q.p75], ['P90', q.p90], ['IQR = Q3 - Q1', q.iqr]];
  $('qRows').innerHTML = rows.map(r => `<tr><td>${r[0]}</td><td class="n"><b>${F2(r[1])}</b></td></tr>`).join('') + `<tr><td>Number of observations (n)</td><td class="n"><b>${q.n}</b></td></tr>`;
  boxPlot($('boxChart'), q);
}
async function pollCorr() {
  const c = await api('/api/stats/correlation?road=' + $('cRoad').value), msg = $('cMsg');
  $('cCount').textContent = 'Paired observations used: n = ' + c.n + ' (' + roadName($('cRoad').value) + ', ' + c.interval + ' s intervals)';
  msg.style.display = c.ok ? 'none' : ''; $('cBody').style.display = c.ok ? '' : 'none';
  if (!c.ok) { msg.textContent = c.reason === 'flat' ? 'Correlation cannot be calculated yet: all paired observations have the same volume or the same waiting time, so there is no variation to correlate. More data is needed.'
    : 'Insufficient data: ' + c.n + ' paired observation(s) so far for ' + roadName($('cRoad').value) + '; at least ' + c.need + ' are needed (one pair = one road in one ' + c.interval + ' s interval). Start the simulation and let it run - use speed 10x.'; return; }
  const a = Math.abs(c.r), strength = a >= 0.7 ? 'strong' : a >= 0.4 ? 'moderate' : a >= 0.2 ? 'weak' : 'very weak or no', dir = c.r > 0 ? 'positive' : c.r < 0 ? 'negative' : '';
  $('cRows').innerHTML = [['Karl Pearson correlation r', c.r.toFixed(4)], ['Regression slope b', c.b.toFixed(4)], ['Regression intercept a', c.a.toFixed(4)], ['Paired observations n', c.n]].map(r => `<tr><td>${r[0]}</td><td class="n"><b>${r[1]}</b></td></tr>`).join('');
  $('cEq').innerHTML = 'Y = a + bX &nbsp;&rarr;&nbsp; <b>Y = ' + c.a.toFixed(4) + (c.b < 0 ? ' - ' : ' + ') + Math.abs(c.b).toFixed(4) + ' X</b>';
  $('cConc').textContent = 'r = ' + c.r.toFixed(4) + ': ' + (dir ? strength + ' ' + dir + ' correlation. ' : 'no linear correlation. ') +
    (c.b > 0 ? 'On average, each extra vehicle per interval is associated with ' + c.b.toFixed(2) + ' s more average waiting time.' : c.b < 0 ? 'On average, each extra vehicle per interval is associated with ' + Math.abs(c.b).toFixed(2) + ' s less average waiting time.' : '') + ' (r\u00B2 = ' + (c.r * c.r * 100).toFixed(1) + '% of the variation in Y is explained by X.) Correlation does not prove cause.';
  scatter($('scatChart'), c.points, c.a, c.b);
}
$('qRoad').onchange = guard(pollQuart); $('cRoad').onchange = guard(pollCorr);
// ---------- 04 Microcontroller ----------
const SEG = { 0: 'abcdef', 1: 'bc', 2: 'abdeg', 3: 'abcdg', 4: 'bcfg', 5: 'acdfg', 6: 'acdefg', 7: 'abc', 8: 'abcdefg', 9: 'abcdfg' };
function seg(c, x, y, d) {
  const on = SEG[d] || '', r = { a: [4, 0, 22, 5], b: [26, 4, 5, 22], c: [26, 30, 5, 22], d: [4, 52, 22, 5], e: [0, 30, 5, 22], f: [0, 4, 5, 22], g: [4, 26, 22, 5] };
  for (const k in r) { c.fillStyle = on.includes(k) ? '#ff3b30' : '#2a1514'; c.fillRect(x + r[k][0], y + r[k][1], r[k][2], r[k][3]); }
}
function drawBoard(m) {
  const cv = $('board'), c = cv.getContext('2d'); c.fillStyle = '#12342b'; c.fillRect(0, 0, 560, 360); c.strokeStyle = '#2d6a58'; c.lineWidth = 3; c.strokeRect(6, 6, 548, 348);
  c.fillStyle = '#0a0a0a'; c.fillRect(215, 150, 130, 60); c.fillStyle = '#ddd'; c.font = '13px Consolas'; c.textAlign = 'center'; c.fillText('ATmega328P / 8051', 280, 175); c.fillText('microcontroller', 280, 193);
  const pos = [[240, 22], [440, 150], [240, 262], [30, 150]], cols = { RED: '#e5383b', YELLOW: '#ffb000', GREEN: '#2fbf71' };
  for (let i = 0; i < 4; i++) {
    const [x, y] = pos[i], sg = m.leds[i]; c.fillStyle = '#e8e8e4'; c.textAlign = 'left'; c.font = 'bold 13px Consolas'; c.fillText(NAMES[i].toUpperCase(), x, y - 4);
    ['RED', 'YELLOW', 'GREEN'].forEach((n, j) => { const cx = x + 18 + j * 42, on = (sg === n) || (n === 'RED' && sg === 'RED'); c.beginPath(); c.arc(cx, y + 22, 14, 0, 7); c.fillStyle = on ? cols[n] : '#2a2b2d'; if (on) { c.shadowColor = cols[n]; c.shadowBlur = 16; } c.fill(); c.shadowBlur = 0; c.strokeStyle = '#777'; c.lineWidth = 1; c.stroke(); });
    c.fillStyle = m.ir[i] ? '#ffc20e' : '#444'; c.fillRect(x, y + 46, 12, 12); c.fillStyle = '#c8c8c4'; c.font = '12px Consolas'; c.fillText('IR A' + i + ' = ' + m.ir[i], x + 18, y + 57);
  }
  c.fillStyle = '#000'; c.fillRect(425, 20, 110, 80); seg(c, 436, 28, Math.floor(m.digit / 10) % 10); seg(c, 484, 28, m.digit % 10);
  c.fillStyle = '#c8c8c4'; c.font = '12px Consolas'; c.textAlign = 'center'; c.fillText('countdown display', 480, 114);
  const b = v => v.toString(2).padStart(8, '0'), h = v => '0x' + v.toString(16).toUpperCase().padStart(2, '0');
  $('p1bin').textContent = b(m.p1); $('p1hex').textContent = h(m.p1); $('p2bin').textContent = b(m.p2); $('p2hex').textContent = h(m.p2);
}

async function pollMcu() {
  if (cur === 'mcu') {
    try {
      drawBoard(await api('/api/mcu'));
    } catch (e) {}
  }
  setTimeout(pollMcu, 300);
}

const code = {};
let codeTab = 'ino';

async function loadCode() {
  if (!code.ino) {
    code.ino = await (await fetch('/hardware/traffic_controller.ino')).text();
    code.asm = await (await fetch('/hardware/traffic_8085.asm')).text();
  }

  $('code').textContent = code[codeTab];
  $('tabIno').className = 'btn' + (codeTab === 'ino' ? ' on' : '');
  $('tabAsm').className = 'btn' + (codeTab === 'asm' ? ' on' : '');
}

$('tabIno').onclick = () => {
  codeTab = 'ino';
  loadCode();
};

$('tabAsm').onclick = () => {
  codeTab = 'asm';
  loadCode();
};
// ---------- 06 J2EE ----------
async function pollJ() {
  if (cur === 'j2ee') try {
    const j = await api('/api/j2ee');
    $('jRows').innerHTML = [['Servlet container', j.server], ['Application started', j.startedAt], ['Total HTTP requests (counted by Filter)', j.requests], ['Active HttpSessions (counted by Listener)', j.sessions], ['Your session id', j.sessionId], ['Logged-in user (session attribute)', j.user === 'null' ? 'nobody' : j.user], ['ApiServlet uptime since init() (s)', j.servletUptime], ['Rows in database table RUNS (JDBC)', j.dbRows]].map(r => `<tr><td>${r[0]}</td><td class="n hl">${r[1]}</td></tr>`).join('');
    $('jRecent').innerHTML = j.recent.map(x => '<div>' + x + '</div>').join('');
  } catch (e) { }
  setTimeout(pollJ, 1000);
}
$('saveBtn').onclick = guard(async () => { const j = await post('/api/save'); toast('Saved. Table RUNS now has ' + j.rows + ' row(s). Open report.jsp to see it.', true); });
$('logoutBtn').onclick = guard(async () => { await post('/api/logout'); user = false; $('loginBtn').textContent = 'Operator login'; toast('Session invalidated', true); });
pollState(); pollAda(); pollStats(); pollMcu(); pollJ(); requestAnimationFrame(frame);
const h0 = location.hash.slice(1); if (h0) { const b = document.querySelector(`#tabs button[data-p="${h0}"]`); if (b) b.click(); }

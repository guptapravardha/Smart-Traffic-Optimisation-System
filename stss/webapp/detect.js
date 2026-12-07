/* Traffic Detection System (Control Room): camera counting, GPS probes, hybrid.
   Uses helpers from app.js: $, api, post, toast, guard, NAMES, D and the live state S.
   Camera: browser webcam (MediaDevices) + TensorFlow.js COCO-SSD -> counts are POSTed to /api/detect/camera.
   GPS:    browser Geolocation (this device) and /probe.html (other phones) -> POST /api/detect/gps/report. */
(() => {
  let sel = null, st = null, selInit = false;
  const LV = ['LOW', 'MODERATE', 'HEAVY'], CLS = { car: 'car', motorcycle: 'bike', bus: 'bus', truck: 'truck' };
  const COL = { car: '#ffc20e', bike: '#2fbf71', bus: '#ff8c1a', truck: '#f3f3f0' };
  const lvlClass = l => l === 'LOW' ? 'g' : l === 'MODERATE' ? 'y' : l === 'HEAVY' ? 'r' : '';
  const lvlChip = l => `<span class="lvl ${lvlClass(l)}">${l === 'LOW' ? 'LOW' : l === 'MODERATE' ? 'MODERATE' : 'HEAVY'}</span>`;
  const esc = s => String(s).replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));

  // ============================================================ mode selection / start / stop
  function showPanels() {
    $('camPanel').hidden = !(sel === 'camera' || sel === 'hybrid');
    $('gpsPanel').hidden = !(sel === 'gps' || sel === 'hybrid');
    $('hybBox').hidden = sel !== 'hybrid';
    document.querySelectorAll('#detOpts .btn').forEach(b => b.classList.toggle('on', b.dataset.m === sel));
  }
  document.querySelectorAll('#detOpts .btn').forEach(b => b.onclick = () => { sel = b.dataset.m; showPanels(); });
  $('detStart').onclick = guard(async () => {
    if (!sel) { toast('Choose Camera, GPS or Hybrid detection first.'); return; }
    const wasFixed = S && S.controller === 'fixed';
    await post('/api/detect/start', { mode: sel });
    toast('Detection started (' + sel + ').' + (wasFixed ? ' Switched to the ADAPTIVE controller and restarted the simulation.' : ''), true);
    refresh();
  });
  $('detStop').onclick = guard(async () => { await post('/api/detect/stop'); toast('Detection stopped. Signal uses the junction sensors again.', true); refresh(); });

  // ============================================================ status polling
  async function refresh() {
    try { st = await api('/api/detect/status'); } catch (e) { return; }
    if (!selInit) { selInit = true; if (st.active) sel = st.mode; showPanels(); $('gpsSrc').value = st.gpsSource; $('gpsPart').value = st.gps.participation; $('gpsRadius').value = st.gps.radius; $('wCam').value = st.weights.camera; }
    render();
  }
  function render() {
    if (!st) return;
    $('detDot').className = 'dot ' + (st.active ? 'g' : '');
    $('detStatus').textContent = st.active ? 'Detection ON - ' + st.mode.toUpperCase() + ' mode drives the adaptive signal' : 'Detection OFF - signals use the junction\'s own sensors';
    $('wTxt').textContent = 'Camera ' + st.weights.camera + '% / GPS ' + st.weights.gps + '%'; if (document.activeElement !== $('wCam')) $('wCam').value = st.weights.camera;
    // table of the four roads
    $('detRows').innerHTML = st.roads.map((r, i) => {
      const c = st.camera.dirs[i], cam = c.observed ? (c.valid ? r.cam.toFixed(0) + ' <span class="dim">(' + c.ageSec + ' s ago)</span>' : '<span class="dim">expired</span>') : '<span class="dim">-</span>';
      const gps = r.gps == null ? '<span class="dim">-</span>' : r.gps.toFixed(0) + (st.gps.simulated ? ' <span class="dim">sim</span>' : '');
      const used = st.active ? '<b>' + r.used + '</b>' : '<span class="dim">off</span>';
      return `<tr><td>${NAMES[i]}</td><td class="n">${cam}</td><td class="n">${gps}</td><td class="n">${used}</td><td>${st.active ? esc(r.src) : '<span class="dim">detection stopped</span>'}</td><td>${st.active || r.gps != null ? lvlChip(r.level) : '<span class="dim">-</span>'}</td><td class="n dim">${r.actual}</td></tr>`;
    }).join('');
    $('detEvents').innerHTML = st.events.map(x => '<div>' + esc(x) + '</div>').join('');
    // gps panel
    const sim = st.gpsSource === 'sim';
    $('gpsSimBox').hidden = !sim; $('gpsRealBox').hidden = sim;
    $('gpsBadge').className = 'badge ' + (sim ? 'sim' : 'live'); $('gpsBadge').textContent = sim ? 'SIMULATED DATA - NOT REAL TRAFFIC' : 'LIVE DEVICE DATA';
    if (document.activeElement.tagName !== 'SELECT' || document.activeElement.id === 'gpsSrc') $('gpsSrc').value = st.gpsSource;
    document.querySelectorAll('[data-l]').forEach(s => { if (document.activeElement !== s) s.value = st.gps.levels[+s.dataset.l]; });
    $('probeUrl').textContent = location.origin + '/probe.html';
    if (!sim) {
      const g = st.gps; if (!G.watch) $('gpsMsg').innerHTML = (g.realDevices ? '<span class="ok">' + g.realDevices + ' device(s) reporting now</span>' : 'No device is reporting.') + ' Reports accepted: ' + g.accepted + ', rejected: ' + g.rejected + '. ' + (g.centerSet ? 'Junction centre is set.' : '<span class="bad">Junction centre not set</span> - press "Set junction centre" on a device standing at the junction.');
    }
    $('gpsCards').innerHTML = st.gps.dirs.map((d, i) => {
      const lc = d.valid ? lvlClass(d.level) : '';
      return `<div class="gtile ${lc}"><b>${NAMES[i]}</b> ${d.valid ? lvlChip(d.level) : '<span class="dim">no data</span>'}` + (d.valid ?
        `<div><span>Participating devices</span><span>${d.devices}</span></div><div><span>Est. vehicles</span><span>${d.estVehicles.toFixed(0)}</span></div><div><span>Average speed</span><span>${d.avgKmh.toFixed(0)} km/h</span></div><div><span>Stopped / slow</span><span>${d.stopped} / ${d.slow}</span></div><div><span>Density score</span><span>${d.density.toFixed(0)}</span></div>`
        : '<div><span>No devices reporting - not treated as zero traffic</span></div>') + '</div>';
    }).join('');
  }
  function renderDecision() {   // live signal info from the main /api/state poll
    if (!S) return;
    $('dAct').textContent = S.active >= 0 ? NAMES[S.active] : '-'; $('dPh').textContent = S.phase === 'ALLRED' ? 'ALL RED' : S.phase;
    $('dRem').textContent = Math.ceil(S.remaining); $('dPlan').textContent = S.controller === 'fixed' ? S.set.fixedGreen : (S.phase === 'GREEN' ? S.planned : '-');
    $('dWhy').textContent = S.explain;
  }
  setInterval(() => { if (cur === 'control') renderDecision(); }, 250);
  setInterval(() => { if (cur === 'control') refresh(); }, 1000);
  refresh();

  // ============================================================ hybrid weights / GPS config
  $('wCam').oninput = () => { $('wTxt').textContent = 'Camera ' + $('wCam').value + '% / GPS ' + (100 - $('wCam').value) + '%'; };
  $('wCam').onchange = guard(async () => { await post('/api/detect/weights', { camera: $('wCam').value }); refresh(); });
  $('gpsSrc').onchange = guard(async () => { await post('/api/detect/gps/config', { source: $('gpsSrc').value }); refresh(); });
  $('gpsPart').onchange = guard(async () => { await post('/api/detect/gps/config', { participation: $('gpsPart').value }); refresh(); });
  $('gpsRadius').onchange = guard(async () => { await post('/api/detect/gps/config', { radius: $('gpsRadius').value }); refresh(); });
  $('gpsClear').onclick = guard(async () => { await post('/api/detect/gps/clear'); refresh(); });
  document.querySelectorAll('[data-l]').forEach(s => s.onchange = guard(async () => { const o = {}; o['l_' + D[+s.dataset.l]] = s.value; await post('/api/detect/gps/sim', o); refresh(); }));

  // ============================================================ GPS (this device = one participating device)
  const G = { watch: null, id: null, last: null, fix: null, sent: 0, lastSend: 0 };
  function deviceId() { if (!G.id) G.id = 'lap-' + (window.crypto && crypto.randomUUID ? crypto.randomUUID() : Math.random().toString(36).slice(2) + Date.now()); return G.id; }
  function metres(a, b) { const R = 6371000, r = Math.PI / 180, dl = (b.latitude - a.latitude) * r, dn = (b.longitude - a.longitude) * r * Math.cos(a.latitude * r); return R * Math.hypot(dl, dn); }
  function gpsStop(msg) { if (G.watch !== null) navigator.geolocation.clearWatch(G.watch); G.watch = null; G.last = null; $('gpsEnable').textContent = 'Enable GPS Detection (this device)'; if (msg) $('gpsMsg').innerHTML = msg; }
  $('gpsEnable').onclick = () => {
    if (G.watch !== null) { gpsStop('GPS sharing stopped on this device.'); return; }
    if (st && st.gpsSource === 'sim') { $('gpsSrc').value = 'real'; post('/api/detect/gps/config', { source: 'real' }).then(refresh); }
    if (!('geolocation' in navigator)) { $('gpsMsg').innerHTML = '<span class="bad">This browser has no Geolocation support.</span> Use Simulation mode.'; return; }
    if (!window.isSecureContext) { $('gpsMsg').innerHTML = '<span class="bad">Location needs a secure page.</span> Open http://localhost:8080 on this computer, or use HTTPS (see README). You can use Simulation mode meanwhile.'; return; }
    $('gpsMsg').textContent = 'Waiting for the browser permission prompt...';
    G.watch = navigator.geolocation.watchPosition(onFix, onErr, { enableHighAccuracy: true, maximumAge: 2000, timeout: 20000 });
    $('gpsEnable').textContent = 'Stop GPS on this device';
  };
  function onErr(e) {
    const m = { 1: '<span class="bad">Location permission denied.</span> Allow location for this site (padlock icon in the address bar) and try again, or use Simulation mode / another participating phone.',
      2: '<span class="bad">Position unavailable</span> (no GPS signal or location services are off). Try near a window, or use Simulation mode.', 3: '<span class="bad">Location request timed out.</span> Trying again automatically...' };
    if (e.code !== 3) gpsStop(m[e.code] || ('GPS error: ' + esc(e.message))); else $('gpsMsg').innerHTML = m[3];
  }
  async function onFix(p) {
    const c = p.coords; G.fix = { latitude: c.latitude, longitude: c.longitude }; const now = Date.now();
    let speed = c.speed;                                           // m/s, null when the device cannot tell
    if ((speed == null || isNaN(speed)) && G.last && now - G.last.t > 500) speed = metres(G.last.c, c) / ((now - G.last.t) / 1000);
    G.last = { c: { latitude: c.latitude, longitude: c.longitude }, t: now };
    if (speed == null || isNaN(speed)) { $('gpsMsg').innerHTML = '<span class="ok">GPS connected</span> (accuracy about ' + Math.round(c.accuracy) + ' m). Measuring speed...'; return; }
    if (now - G.lastSend < 1000) return; G.lastSend = now;
    const o = { device: deviceId(), lat: c.latitude, lng: c.longitude, speed: Math.max(0, speed) }; if (c.heading != null && !isNaN(c.heading)) o.heading = c.heading;
    try {
      const j = await post('/api/detect/gps/report', o); G.sent++;
      const why = { counted: 'counted on one of the four roads', 'outside-radius': 'outside the junction radius - not counted', 'moving-away': 'moving away from the junction - not counted', 'junction-center-not-set': 'junction centre is not set yet', invalid: 'invalid reading' };
      $('gpsMsg').innerHTML = '<span class="ok">GPS connected</span> - accuracy about ' + Math.round(c.accuracy) + ' m, speed ' + (speed * 3.6).toFixed(0) + ' km/h, reports sent: ' + G.sent + '. This device is ' + (why[j.result] || j.result) + '. <span class="dim">(Exact position is never shown or stored.)</span>';
    } catch (e) { $('gpsMsg').innerHTML = '<span class="bad">' + esc(e.message) + '</span>'; }
  }
  $('gpsCenter').onclick = guard(async () => {
    if (!G.fix) { toast('Press "Enable GPS Detection" first and wait for a GPS fix (stand at the junction).'); return; }
    await post('/api/detect/gps/config', { source: 'real', lat: G.fix.latitude, lng: G.fix.longitude }); toast('Junction centre saved. Devices within the radius are now assigned to N/E/S/W by direction.', true); refresh();
  });

  // ============================================================ CAMERA
  const C = { stream: null, model: null, modelP: null, cdT: null, busy: false, autoT: null };
  const wrap = $('camWrap'), vid = $('camVideo'), shot = $('camShot'), over = $('camOver');
  const setMsg = (h, bad) => { $('camMsg').innerHTML = h; $('camMsg').style.borderColor = bad ? '#e5383b' : ''; };
  function ui() {
    const live = !!C.stream, cd = !!C.cdT;
    $('camStart').disabled = live; $('camStop').disabled = !live; $('camSrc').disabled = false;
    $('camCapture').disabled = !live || cd || C.busy; $('camCancel').disabled = !cd; $('camAgain').disabled = !live || cd || C.busy || !wrap.classList.contains('shot');
    wrap.classList.toggle('live', live || wrap.classList.contains('shot'));
    $('camRoadBox').hidden = $('camLayout').value === 'quad';
  }
  function loadScript(src) { return new Promise((ok, bad) => { const s = document.createElement('script'); s.src = src; s.onload = ok; s.onerror = () => bad(new Error('Could not load ' + src)); document.head.appendChild(s); }); }
  function loadModel() {
    if (C.model) return Promise.resolve(C.model); if (C.modelP) return C.modelP;
    C.modelP = (async () => {
      $('camModel').textContent = 'Loading the AI model (COCO-SSD). The first time this needs an internet connection...';
      if (!window.tf) await loadScript('/vendor/tf.min.js'); if (!window.cocoSsd) await loadScript('/vendor/coco-ssd.min.js');
      let local = false; try { local = (await fetch('/models/coco-ssd/model.json', { method: 'HEAD' })).ok; } catch (e) { }
      const opt = { base: 'mobilenet_v2' }; if (local) opt.modelUrl = '/models/coco-ssd/model.json';
      C.model = await cocoSsd.load(opt);
      $('camModel').textContent = 'AI model ready (' + (local ? 'local files in webapp/models' : 'downloaded from Google storage') + ').'; return C.model;
    })().catch(e => { C.modelP = null; $('camModel').innerHTML = '<span class="bad">AI model could not be loaded: ' + esc(e.message) + '.</span> It needs internet once, or local files (see README, "Offline model"). GPS and Simulation still work.'; throw e; });
    return C.modelP;
  }
  async function listCams() {
    try {
      const devs = (await navigator.mediaDevices.enumerateDevices()).filter(d => d.kind === 'videoinput'), cur = $('camSrc').value;
      $('camSrc').innerHTML = '<option value="">Built-in webcam (default)</option>' + devs.map((d, i) => `<option value="${esc(d.deviceId)}">${esc(d.label || 'Camera ' + (i + 1))}</option>`).join(''); $('camSrc').value = cur;
    } catch (e) { }
  }
  function camError(e) {
    let m;
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) m = 'This page cannot use the camera because it is not secure. Open <b>http://localhost:8080</b> on this computer, or serve the site over HTTPS (see README).';
    else if (e.name === 'NotAllowedError' || e.name === 'SecurityError') m = 'Camera permission was denied. Click the camera/padlock icon in the address bar, choose Allow, then press Start Camera again.';
    else if (e.name === 'NotFoundError' || e.name === 'OverconstrainedError') m = 'No camera was found (or the selected camera is not available). Plug in a webcam or pick another source.';
    else if (e.name === 'NotReadableError' || e.name === 'AbortError') m = 'The camera is busy - another program or browser tab is using it. Close it and try again.';
    else m = 'Camera error: ' + esc(e.message || e.name);
    setMsg('<span class="bad">' + m + '</span><br>You can continue with <b>GPS detection</b> or the normal simulation.', true); $('camToGps').hidden = false;
  }
  $('camToGps').onclick = () => { sel = 'gps'; showPanels(); };
  async function camStart() {
    $('camToGps').hidden = true; setMsg('Requesting camera permission...');
    try {
      if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) throw new Error('insecure');
      const id = $('camSrc').value, v = { width: { ideal: 1280 }, height: { ideal: 720 } }; if (id) v.deviceId = { exact: id };
      C.stream = await navigator.mediaDevices.getUserMedia({ video: v, audio: false });
    } catch (e) { C.stream = null; camError(e); ui(); return; }
    vid.srcObject = C.stream; wrap.classList.remove('shot');
    vid.onloadedmetadata = () => { wrap.style.aspectRatio = vid.videoWidth + '/' + vid.videoHeight; drawZones(over, vid.videoWidth, vid.videoHeight); };
    C.stream.getVideoTracks()[0].onended = () => { camStop(); setMsg('<span class="bad">The camera was disconnected.</span> Detection continues with the other sources (or the junction sensors). Press Start Camera to reconnect.', true); };
    await listCams(); setMsg('<span class="ok">Camera is live.</span> Press <b>Capture Traffic</b>; a 5-second countdown gives you time to aim the camera.'); ui(); loadModel().catch(() => { });
  }
  function camStop() {
    cancelCd(true); clearTimeout(C.autoT); if (C.stream) C.stream.getTracks().forEach(t => t.stop()); C.stream = null; vid.srcObject = null;
    wrap.classList.remove('shot', 'live'); clearCanvas(over); setMsg('Camera stopped.'); ui();
  }
  $('camStart').onclick = camStart; $('camStop').onclick = camStop;
  $('camSrc').onchange = async () => { if (C.stream) { camStop(); await camStart(); } };
  $('camLayout').onchange = () => { ui(); drawZones(over, over.width, over.height); };
  function clearCanvas(c) { c.getContext('2d').clearRect(0, 0, c.width, c.height); }
  function drawZones(c, w, h) {   // diagonal lines that split an overhead picture into the four approaches
    c.width = w || 640; c.height = h || 360; const g = c.getContext('2d'); g.clearRect(0, 0, c.width, c.height);
    if ($('camLayout').value !== 'quad') return;
    g.strokeStyle = 'rgba(255,194,14,.8)'; g.lineWidth = Math.max(2, c.width / 400); g.setLineDash([12, 8]); g.beginPath(); g.moveTo(0, 0); g.lineTo(c.width, c.height); g.moveTo(c.width, 0); g.lineTo(0, c.height); g.stroke(); g.setLineDash([]);
    g.fillStyle = '#ffc20e'; g.font = 'bold ' + Math.round(c.height / 14) + 'px Consolas,monospace'; g.textAlign = 'center';
    g.fillText('NORTH', c.width / 2, c.height * 0.09); g.fillText('SOUTH', c.width / 2, c.height * 0.97); g.fillText('WEST', c.width * 0.07, c.height / 2); g.fillText('EAST', c.width * 0.93, c.height / 2);
  }
  function showCd(t, small) { const e = $('camCd'); e.textContent = t; e.className = 'cd on' + (small ? ' small' : ''); }
  function hideCd() { $('camCd').className = 'cd'; }
  function cancelCd(silent) { if (C.cdT) { clearInterval(C.cdT); C.cdT = null; hideCd(); if (!silent) setMsg('Countdown cancelled. Nothing was captured.'); } ui(); }
  function startCountdown() {
    if (!C.stream || C.cdT || C.busy) return; clearTimeout(C.autoT);
    wrap.classList.remove('shot'); drawZones(over, vid.videoWidth, vid.videoHeight); let n = 5; showCd(n); setMsg('Get ready... the picture is taken when the countdown reaches zero. Press <b>Cancel</b> to stop.');
    C.cdT = setInterval(() => { n--; if (n > 0) showCd(n); else { clearInterval(C.cdT); C.cdT = null; showCd('CAPTURED', true); setTimeout(hideCd, 700); capture(); } }, 1000); ui();
  }
  $('camCapture').onclick = startCountdown; $('camCancel').onclick = () => cancelCd(false); $('camAgain').onclick = startCountdown;
  function grabFrame() { shot.width = vid.videoWidth; shot.height = vid.videoHeight; shot.getContext('2d').drawImage(vid, 0, 0); wrap.classList.add('shot'); }
  async function capture() { grabFrame(); await analyse(shot, 'camera'); }
  $('camFile').onclick = () => $('camFileIn').click();
  $('camFileIn').onchange = e => {
    const f = e.target.files[0]; e.target.value = ''; if (!f) return; const im = new Image();
    im.onload = () => { shot.width = im.naturalWidth; shot.height = im.naturalHeight; shot.getContext('2d').drawImage(im, 0, 0); wrap.style.aspectRatio = im.naturalWidth + '/' + im.naturalHeight; wrap.classList.add('shot', 'live'); URL.revokeObjectURL(im.src); analyse(shot, 'file'); };
    im.onerror = () => setMsg('<span class="bad">That file could not be read as an image.</span>', true); im.src = URL.createObjectURL(f);
  };

  async function analyse(canvas, origin) {
    C.busy = true; ui(); over.width = canvas.width; over.height = canvas.height;
    try {
      setMsg('Analysing the picture with the AI model...'); const model = await loadModel();
      const preds = (await model.detect(canvas, 100, 0.35)).filter(p => CLS[p.class]).map(p => ({ type: CLS[p.class], score: p.score, box: p.bbox }));
      const quad = $('camLayout').value === 'quad', road = $('camRoad').value, W = canvas.width, H = canvas.height;
      const zone = p => { if (!quad) return road; const cx = (p.box[0] + p.box[2] / 2) / W - .5, cy = (p.box[1] + p.box[3] / 2) / H - .5; return Math.abs(cy) * W / H >= Math.abs(cx) ? (cy < 0 ? 'N' : 'S') : (cx > 0 ? 'E' : 'W'); };
      const cnt = {}; D.forEach(d => cnt[d] = { car: 0, bike: 0, bus: 0, truck: 0 }); preds.forEach(p => { p.z = zone(p); cnt[p.z][p.type]++; });
      drawZones(over, W, H); const g = over.getContext('2d'), lw = Math.max(2, W / 320); g.font = 'bold ' + Math.max(12, Math.round(W / 50)) + 'px Consolas,monospace'; g.textBaseline = 'top';
      preds.forEach(p => { const [x, y, w, h] = p.box, t = p.type + ' ' + Math.round(p.score * 100) + '%'; g.lineWidth = lw; g.strokeStyle = COL[p.type]; g.strokeRect(x, y, w, h); const tw = g.measureText(t).width + 8, th = Math.max(16, W / 42); g.fillStyle = COL[p.type]; g.fillRect(x, Math.max(0, y - th), tw, th); g.fillStyle = '#111'; g.fillText(t, x + 4, Math.max(0, y - th) + 2); });
      showResult(preds, cnt, quad ? D : [road], quad);
      const o = { layout: quad ? 'quad' : 'single:' + road, sync: '1', conf: preds.length ? preds.reduce((a, p) => a + p.score, 0) / preds.length : 0 };
      (quad ? D : [road]).forEach(d => { o['o_' + d] = 1; ['car', 'bike', 'bus', 'truck'].forEach(t => o[t + '_' + d] = cnt[d][t]); });
      await post('/api/detect/camera', o); refresh();
      const active = st && st.active && (st.mode === 'camera' || st.mode === 'hybrid');
      setMsg(preds.length ? '<span class="ok">Picture analysed.</span> ' + (active ? 'The counts were sent to the adaptive signal controller.' : 'Counts saved, but detection is not running in a camera mode - press <b>Start Detection</b> so the signal uses them.')
        : 'No vehicles found in this picture. For the road(s) in view this is recorded as 0 vehicles. If that is wrong, aim the camera better and press <b>Capture another</b>.');
      if (origin === 'camera' && $('camAuto').checked && C.stream) C.autoT = setTimeout(startCountdown, Math.max(10, +$('camAutoSec').value || 30) * 1000);
    } catch (e) { setMsg('<span class="bad">' + (C.model ? esc(e.message) : 'The AI model is not available, so the picture could not be analysed (' + esc(e.message) + ').') + '</span> The camera itself works. Connect to the internet once (or install the model files, see README) - or continue with GPS / simulation.', true); $('camToGps').hidden = false; }
    C.busy = false; ui();
  }
  function showResult(preds, cnt, roads, quad) {
    const tot = { car: 0, bike: 0, bus: 0, truck: 0 }; preds.forEach(p => tot[p.type]++); const n = preds.length, avg = n ? Math.round(100 * preds.reduce((a, p) => a + p.score, 0) / n) : 0;
    let h = `<div class="kpis" style="grid-template-columns:repeat(3,1fr)"><div class="kpi"><b>${n}</b><span>Vehicles detected</span></div><div class="kpi"><b>${n ? avg + '%' : '-'}</b><span>Average confidence</span></div><div class="kpi"><b>${new Date().toLocaleTimeString()}</b><span>Captured at</span></div></div>`;
    h += '<table style="margin-top:8px"><thead><tr><th>Category</th><th class="n">Count</th></tr></thead><tbody>' + [['car', 'Cars'], ['bike', 'Motorcycles'], ['bus', 'Buses'], ['truck', 'Trucks']].map(([k, l]) => `<tr><td><i style="display:inline-block;width:10px;height:10px;background:${COL[k]};margin-right:6px"></i>${l}</td><td class="n">${tot[k]}</td></tr>`).join('') + '</tbody></table>';
    h += '<table style="margin-top:8px"><thead><tr><th>Road</th><th class="n">Vehicles</th></tr></thead><tbody>' + D.map((d, i) => { const seen = roads.includes(d), c = cnt[d]; return `<tr><td>${NAMES[i]}</td><td class="n">${seen ? c.car + c.bike + c.bus + c.truck : '<span class="dim">not in view</span>'}</td></tr>`; }).join('') + '</tbody></table>';
    if (!quad) h += '<div class="note">One-road view: the other roads are <b>not</b> counted as empty; they keep using GPS or the junction sensors. Capture each road in turn if you want all four.</div>';
    if (n) h += '<div class="note" style="margin-top:6px">' + preds.slice().sort((a, b) => b.score - a.score).slice(0, 10).map(p => p.type + ' ' + Math.round(p.score * 100) + '%').join(' &middot; ') + '</div>';
    $('camRes').innerHTML = h;
  }
  $('camAuto').onchange = () => { if (!$('camAuto').checked) clearTimeout(C.autoT); };
  window.addEventListener('beforeunload', () => { if (C.stream) C.stream.getTracks().forEach(t => t.stop()); });
  ui(); showPanels();
})();

# Smart Traffic Signal System  (Skill Project)

A four-way junction control room written in **Java (Servlets + JSP + JDBC)** with a browser screen.
One project, five subjects:

| Tab | Subject | What it shows |
|---|---|---|
| 01 Control Room | all | live junction, adaptive vs fixed signals |
| 02 Algorithms | Analysis & Design of Algorithms | greedy choice, merge sort, recurrence, complexity, measured comparisons |
| 03 Statistics | Statistics | mean, median, variance, SD, 95% CI, histogram, quartiles/percentiles + box plot, Pearson correlation + regression |
| 04 Controller Board | Microprocessor & Microcontroller | live output pins, Arduino code, 8051 assembly, timer calculation |
| 05 Graphics Lab | Computer Graphics | Bresenham, midpoint circle, matrices, Cohen-Sutherland (and used to draw the junction) |
| 06 Web Server | J2EE | Servlet, Filter, Listener, HttpSession, JSP, EL, JavaBean, JDBC, MVC |

## Run on Windows
1. Install **JDK 17 or newer** (adoptium.net). Check in PowerShell: `javac -version`
2. Double-click **run.bat**. It compiles the Java code and opens http://localhost:8080
3. Keep the black window open. Press Ctrl+C there to stop.

PowerShell alternative:
```powershell
javac -nowarn -cp "lib/*" -d out src\traffic\*.java
java -cp "out;lib/*" traffic.Main 8080
```
Port busy? `java -cp "out;lib/*" traffic.Main 9090` then open http://localhost:9090

## 5-minute demo
1. **01**: scenario "One busy road (North)" -> speed 5x -> watch North get longer green. Click *Fixed time* to compare, back to *Adaptive*.
2. **02**: show live scores, ranking after merge sort, and the bubble-vs-merge graph.
3. **03**: let it run at 10x for a minute, show histogram, then the quartile table/box plot and the correlation scatter plot with regression line.
4. **04**: board LEDs follow the junction; show Arduino and 8051 code.
5. **05**: move the sliders of each algorithm.
6. **06**: click *Operator login*, then *next green*; *Save run to database*; *Open report.jsp*.

## Files
```
src/traffic/  Vehicle Settings Controller Simulation MergeSort StatsUtil   (model)
              ApiServlet ReportServlet LogFilter AppListener Engine Dao Main (J2EE)
webapp/       index.html style.css app.js cg.js labs.js report.jsp hardware/
lib/          Tomcat embed jars, H2 database jar, ECJ (JSP compiler)
```
Operator login: **operator / traffic123**.

## Honest limits
Vehicles go straight (no turns), one lane per road, one road green at a time. Traffic is simulated (Poisson arrivals). The controller board is simulated on screen; the Arduino/8051 code is real but was not run on hardware here.


---
## NEW: Traffic Detection System (Control Room, bottom card)
Three options feed the **adaptive** controller: **Camera**, **GPS**, **Hybrid**. Pick one, press **Start Detection**; **Stop Detection** returns to the original junction sensors. Fixed-time signals ignore detection (Start switches to Adaptive).

**Camera** - Start Camera (browser asks permission) -> Capture Traffic -> visible 5-4-3-2-1 countdown (Cancel allowed) -> frame captured -> TensorFlow.js COCO-SSD finds cars, motorcycles, buses, trucks with boxes + confidence -> counts POSTed to `/api/detect/camera`. "One road" view only updates that road; "overhead" view splits the picture into N/E/S/W zones. "Capture another" and optional auto-repeat exist. Counts are a snapshot: vehicles that pass the stop line are subtracted until it expires (120 s). Missing roads are never treated as zero.
**Model:** TF.js is bundled in `webapp/vendor`; the model weights download from Google storage on first use (internet needed). Offline: save the COCO-SSD `model.json` + shards into `webapp/models/coco-ssd/` and it is used automatically.

**GPS** - Source *Simulation* (labelled SIMULATED, per-road Low/Moderate/Heavy) or *Real devices*. Real devices POST speed + position to `/api/detect/gps/report`; the server picks the approach by bearing from the junction centre, ignores devices outside the radius or driving away, then discards coordinates (only approach/speed/time kept; ids hashed; dashboard shows aggregates only). One laptop cannot see four roads: other phones open `/probe.html`. Set the junction centre from a device standing at the junction. Density = devices / participation rate; congestion Green/Yellow/Red from density + average speed.
**HTTPS:** browsers allow camera/location only on `localhost` or HTTPS. A self-signed HTTPS port (8443, `java ... traffic.Main 8080 8443`) is created automatically using `keytool`; phones must accept the certificate warning, then open `https://<laptop-ip>:8443/probe.html`.

**Hybrid** - per road: weighted average (default Camera 60 / GPS 40, slider) of the two estimates of the *same* vehicles, so nothing is double counted. If one source is missing the other is used alone; if both, the road falls back to the junction sensor and is labelled "NO DATA".

Controller reasons are shown ("North selected because it has the highest estimated traffic density and longest waiting time..."). Phases, yellow/all-red, min/max green (up to 120 s) and fairness are unchanged. New files: `Detection.java`, `DetectionServlet.java`, `detect.js`, `probe.html`, `vendor/`. DB: table `detection_log`, column `runs.detection_mode`.

**Tested here:** compile; GPS sim, camera POST, hybrid weights, real-GPS filtering, source timeout fallback, 0 safety faults; browser UI incl. countdown/cancel/permission flows. **Not tested here:** actual vehicle detection (the sandbox could not download the model weights) and a physical phone.

# Viva cheat sheet

**One line:** A junction signal controller that picks the next green with a greedy algorithm, is tested with statistics, drives microcontroller outputs, is drawn with our own graphics code and served by Java servlets/JSP.

## ADA (Analysis & Design of Algorithms)
* Problem: choose next road and green time. Fixed timer wastes green on empty roads.
* **Greedy**: each time, pick the road with the highest score = 100 x (0.6 x queue/12 + 0.4 x wait/90). Waiting term = aging, so nobody starves; >90 s forces that road next.
* **Merge sort** ranks the roads. Divide-conquer, T(n)=2T(n/2)+n = O(n log n), extra space O(n). Bubble sort is O(n^2): see the graph (n=2048: ~20 thousand vs ~2 million comparisons).
* One simulation step is O(V). Green time = 8 + 2 x (queue-2), clamped 8..45 s.
* Q: Is greedy optimal? Not always; it is a good, fast heuristic here and provably starvation-free because of aging.

## Statistics
* Waiting time sample: mean, median, variance (n-1), SD, 95% CI = mean +- t s/sqrt(n).
* **Quartiles/percentiles**: sorted waits, position = (n-1)p/100 with linear interpolation; Q1=P25, Q2=P50, Q3=P75, IQR=Q3-Q1. Box plot shows min, Q1, median, Q3, max.
* **Karl Pearson r** = Sxy / sqrt(Sxx Syy) between traffic volume X (vehicles crossing in a 30 s interval) and their average wait Y, one pair per road per interval.
* **Regression of Y on X**: b = Sxy/Sxx, a = ybar - b xbar, Y = a + bX (least squares).

## Microprocessor & Microcontroller
* Microcontroller = CPU + RAM + ROM + timers + I/O on one chip (8051, ATmega328P). Microprocessor needs external memory/I/O.
* 8051: 12 MHz -> 1 machine cycle = 1 us. 50 ms = 50000 cycles -> TH0:TL0 = 65536-50000 = 15536 = 3CB0H, Timer0 mode 1. 20 x 50 ms = 1 s.
* Ports: P1 = North+East, P2 = South+West; bit0 red, bit1 yellow, bit2 green. Table of 12 states (MOVC A,@A+DPTR).
* Arduino: LEDs on D2-D13 through 220 ohm resistors, IR sensors on A0-A3, finite state machine with millis().
* Safety: all-red between roads; never two greens.

## Computer Graphics
* **Bresenham**: integer line, p0 = 2dy - dx; p<0 -> (x+1,y), p += 2dy; else (x+1,y+1), p += 2(dy-dx). Used for road edges/dashed lines.
* **Midpoint circle**: p0 = 1 - r; 8-way symmetry. Used for signal lamps.
* **Scan-line polygon fill**: even-odd rule. Used for roads and vehicles.
* **2D transformations**: 3x3 homogeneous matrices, M = T x R x S. Used to place and rotate every vehicle.
* **Cohen-Sutherland** clipping: 4-bit outcodes (top, bottom, right, left); accept if both 0, reject if AND != 0.

## J2EE
* Tomcat = servlet/JSP container. **MVC**: ApiServlet/ReportServlet = controller, Java classes = model, report.jsp = view.
* Servlet life cycle: init(), service() -> doGet()/doPost(), destroy().
* **Filter** (LogFilter) counts requests; **Listeners** (AppListener) start the simulation and count sessions.
* **HttpSession**: operator login; request without login -> HTTP 403.
* **ServletContext**: shared Engine and Dao. **RequestDispatcher.forward** from ReportServlet to report.jsp; JSP uses scriptlet, EL (${bean.avgWait}) and a JavaBean.
* **JDBC**: Dao uses Connection, PreparedStatement, ResultSet on an H2 database, table RUNS.

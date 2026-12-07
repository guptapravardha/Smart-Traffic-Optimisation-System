// ===== 4-way traffic signal controller : Arduino Uno (ATmega328P) =====
// Finite state machine:  GREEN -> YELLOW -> ALL RED -> next road
// IR sensors at the stop lines make the green time adaptive (extended while cars are still waiting).

const int RED[4]    = {2, 5, 8, 11};      // North, East, South, West
const int YELLOW[4] = {3, 6, 9, 12};
const int GREEN[4]  = {4, 7, 10, 13};
const int IR[4]     = {A0, A1, A2, A3};   // LOW = vehicle present (typical IR obstacle module)

const unsigned long MIN_GREEN = 8000;     // milliseconds
const unsigned long MAX_GREEN = 20000;
const unsigned long YELLOW_MS = 3000;
const unsigned long ALL_RED   = 2000;

enum State { GREEN_ST, YELLOW_ST, ALLRED_ST };
State state = ALLRED_ST;
int road = 3;                              // road that was green last
unsigned long stateStart = 0;

void allRed() {
  for (int i = 0; i < 4; i++) {
    digitalWrite(RED[i], HIGH); digitalWrite(YELLOW[i], LOW); digitalWrite(GREEN[i], LOW);
  }
}

void setup() {
  for (int i = 0; i < 4; i++) {
    pinMode(RED[i], OUTPUT); pinMode(YELLOW[i], OUTPUT); pinMode(GREEN[i], OUTPUT);
    pinMode(IR[i], INPUT);
  }
  Serial.begin(9600);
  allRed();
  stateStart = millis();
}

void loop() {
  unsigned long elapsed = millis() - stateStart;

  if (state == ALLRED_ST && elapsed >= ALL_RED) {
    road = (road + 1) % 4;                 // next road in order N, E, S, W
    allRed();
    digitalWrite(RED[road], LOW); digitalWrite(GREEN[road], HIGH);
    state = GREEN_ST; stateStart = millis();
    Serial.print("GREEN road "); Serial.println(road);
  }
  else if (state == GREEN_ST) {
    bool carWaiting = (digitalRead(IR[road]) == LOW);
    // end green after MIN_GREEN if nobody is waiting, or at MAX_GREEN in any case
    if ((elapsed >= MIN_GREEN && !carWaiting) || elapsed >= MAX_GREEN) {
      digitalWrite(GREEN[road], LOW); digitalWrite(YELLOW[road], HIGH);
      state = YELLOW_ST; stateStart = millis();
    }
  }
  else if (state == YELLOW_ST && elapsed >= YELLOW_MS) {
    allRed();                              // clearance time: every road is red
    state = ALLRED_ST; stateStart = millis();
  }
}

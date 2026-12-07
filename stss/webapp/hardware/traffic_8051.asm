; ===== 4-way traffic signal : 8051, 12 MHz crystal =====
; P1 = North (bits 0-2) and East (bits 3-5)     P2 = South (bits 0-2) and West (bits 3-5)
; For each road: bit0 = RED, bit1 = YELLOW, bit2 = GREEN
; 12 states (green, yellow, all-red for each road). Pattern bytes come from a lookup table.

        ORG 0000H
START:  MOV R0,#0              ; R0 = state number 0..11
LOOP:   MOV DPTR,#PATTERN
        MOV A,R0
        RL A                   ; A = R0 x 2 (two bytes per state)
        MOV R2,A
        MOVC A,@A+DPTR         ; byte 1 -> P1 pattern
        MOV P1,A
        MOV A,R2
        INC A
        MOVC A,@A+DPTR         ; byte 2 -> P2 pattern
        MOV P2,A
        MOV DPTR,#TIMES
        MOV A,R0
        MOVC A,@A+DPTR         ; duration of this state in seconds
        MOV R1,A
WAIT:   ACALL DELAY1S
        DJNZ R1,WAIT           ; repeat 1 s delay R1 times
        INC R0
        CJNE R0,#12,LOOP       ; after state 11 go back to state 0
        SJMP START

DELAY1S: MOV R3,#20            ; 20 x 50 ms = 1 s
D50:    MOV TMOD,#01H          ; Timer0, mode 1 (16-bit)
        MOV TH0,#3CH           ; 65536 - 50000 = 15536 = 3CB0H
        MOV TL0,#0B0H
        SETB TR0               ; start timer
HERE:   JNB TF0,HERE           ; wait for overflow
        CLR TR0
        CLR TF0
        DJNZ R3,D50
        RET

;            P1  P2
PATTERN: DB 0CH,09H            ; 0  North GREEN
         DB 0AH,09H            ; 1  North YELLOW
         DB 09H,09H            ; 2  all RED
         DB 21H,09H            ; 3  East GREEN
         DB 11H,09H            ; 4  East YELLOW
         DB 09H,09H            ; 5  all RED
         DB 09H,0CH            ; 6  South GREEN
         DB 09H,0AH            ; 7  South YELLOW
         DB 09H,09H            ; 8  all RED
         DB 09H,21H            ; 9  West GREEN
         DB 09H,11H            ; 10 West YELLOW
         DB 09H,09H            ; 11 all RED
TIMES:   DB 20,3,2, 20,3,2, 20,3,2, 20,3,2   ; seconds: green, yellow, all-red
        END

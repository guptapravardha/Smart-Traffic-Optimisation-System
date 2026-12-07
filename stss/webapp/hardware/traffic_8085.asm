
; 8085 FOUR-WAY TRAFFIC SIGNAL CONTROLLER
; Interface: 8085 Microprocessor + 8255 PPI
; Port A = North and East signals
; Port B = South and West signals
; 8255 I/O addresses: PA=80H, PB=81H, PC=82H, CR=83H
; Bit order: RED=bit0, YELLOW=bit1, GREEN=bit2

        MVI A, 80H
        OUT 83H          ; 8255 Mode 0, all ports output

START:  ; NORTH GREEN
        MVI A, 0CH
        OUT 80H
        MVI A, 09H
        OUT 81H
        CALL DELAY

        ; NORTH YELLOW
        MVI A, 0AH
        OUT 80H
        CALL DELAY

        ; ALL RED
        CALL ALLRED
        CALL DELAY

        ; EAST GREEN
        MVI A, 21H
        OUT 80H
        CALL DELAY

        ; EAST YELLOW
        MVI A, 11H
        OUT 80H
        CALL DELAY

        ; ALL RED
        CALL ALLRED
        CALL DELAY

        ; SOUTH GREEN
        MVI A, 09H
        OUT 80H
        MVI A, 0CH
        OUT 81H
        CALL DELAY

        ; SOUTH YELLOW
        MVI A, 0AH
        OUT 81H
        CALL DELAY

        ; ALL RED
        CALL ALLRED
        CALL DELAY

        ; WEST GREEN
        MVI A, 09H
        OUT 80H
        MVI A, 21H
        OUT 81H
        CALL DELAY

        ; WEST YELLOW
        MVI A, 11H
        OUT 81H
        CALL DELAY

        ; ALL RED
        CALL ALLRED
        CALL DELAY

        JMP START

ALLRED:
        MVI A, 09H
        OUT 80H
        OUT 81H
        RET

; Software delay routine (approximate)
DELAY:
        MVI B, 0FFH
D1:     MVI C, 0FFH
D2:     DCR C
        JNZ D2
        DCR B
        JNZ D1
        RET

        END

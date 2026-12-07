      *****************************************************************
      * Harness stand-in for the LE service CEE3ABD (abnormal end).
      * Reports the user abend code on SYSERR and ends the run unit
      * with return code 16, which the harness records as an abend.
      *****************************************************************
       IDENTIFICATION DIVISION.
       PROGRAM-ID. CEE3ABD.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  WS-CODE                 PIC 9(9) VALUE 0.
       LINKAGE SECTION.
       01  LS-ABCODE               PIC S9(9) BINARY.
       01  LS-TIMING               PIC S9(9) BINARY.
       PROCEDURE DIVISION USING LS-ABCODE LS-TIMING.
           IF ADDRESS OF LS-ABCODE NOT = NULL
              MOVE LS-ABCODE TO WS-CODE
           END-IF
           DISPLAY 'CEE3ABD: ABEND U' WS-CODE UPON SYSERR
           STOP RUN RETURNING 16.

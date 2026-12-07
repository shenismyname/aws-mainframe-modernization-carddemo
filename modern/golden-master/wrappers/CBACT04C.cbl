      *****************************************************************
      * Harness stand-in for z/OS EXEC PGM=CBACT04C,PARM='...': passes
      * the command line to CBACT04C the way the system passes a PARM
      * (halfword length followed by the PARM text).
      *****************************************************************
       IDENTIFICATION DIVISION.
       PROGRAM-ID. CBACT04W.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  WS-PARM                 PIC X(100).
       01  EXTERNAL-PARMS.
           05  PARM-LENGTH         PIC S9(04) COMP.
           05  PARM-TEXT           PIC X(100).
       PROCEDURE DIVISION.
           ACCEPT WS-PARM FROM COMMAND-LINE
           MOVE WS-PARM TO PARM-TEXT
           MOVE 0 TO PARM-LENGTH
           INSPECT FUNCTION REVERSE(WS-PARM)
               TALLYING PARM-LENGTH FOR LEADING SPACE
           COMPUTE PARM-LENGTH = LENGTH OF WS-PARM - PARM-LENGTH
           CALL 'CBACT04C' USING EXTERNAL-PARMS
           STOP RUN.

#!/usr/bin/env bash
# Emits a COBOL program that copies a fixed-length sequential (PS) file into
# a GnuCOBOL indexed file (mode "load", like IDCAMS REPRO into an empty KSDS:
# keys must be ascending and unique) or back out in key order (mode "unload").
#
# usage: gen-ksds.sh load|unload PROGRAM-ID RECLEN KEYOFF KEYLEN [ALTOFF:ALTLEN ...]
# Offsets are 0-based, as in IDCAMS KEYS(len off). Alternate keys allow
# duplicates (NONUNIQUEKEY).
set -euo pipefail
mode=$1 pgm=$2 reclen=$3 keyoff=$4 keylen=$5
shift 5
alts=("$@")

field() { # name offset length reclen
  local name=$1 off=$2 len=$3 rl=$4 rest
  rest=$((rl - off - len))
  [ "$off" -gt 0 ] && printf '           05  FILLER            PIC X(%d).\n' "$off"
  printf '           05  %-17s PIC X(%d).\n' "$name" "$len"
  [ "$rest" -gt 0 ] && printf '           05  FILLER            PIC X(%d).\n' "$rest"
  return 0
}

cat <<COB
       IDENTIFICATION DIVISION.
       PROGRAM-ID. ${pgm}.
       ENVIRONMENT DIVISION.
       INPUT-OUTPUT SECTION.
       FILE-CONTROL.
           SELECT PS-FILE ASSIGN TO PSFILE
                  ORGANIZATION IS SEQUENTIAL
                  FILE STATUS IS PS-STATUS.
           SELECT KSDS-FILE ASSIGN TO KSDSFILE
                  ORGANIZATION IS INDEXED
                  ACCESS MODE IS SEQUENTIAL
                  RECORD KEY IS KSDS-KEY
COB
i=0
for a in "${alts[@]}"; do
  i=$((i + 1))
  printf '                  ALTERNATE RECORD KEY IS KSDS-ALT%d\n' "$i"
  printf '                      WITH DUPLICATES\n'
done
cat <<COB
                  FILE STATUS IS KSDS-STATUS.
       DATA DIVISION.
       FILE SECTION.
       FD  PS-FILE.
       01  PS-REC                PIC X(${reclen}).
       FD  KSDS-FILE.
       01  KSDS-REC.
COB
field KSDS-KEY "$keyoff" "$keylen" "$reclen"
i=0
for a in "${alts[@]}"; do
  i=$((i + 1))
  printf '       01  KSDS-ALT-REC%d.\n' "$i"
  field "KSDS-ALT$i" "${a%%:*}" "${a##*:}" "$reclen"
done
cat <<COB
       WORKING-STORAGE SECTION.
       01  PS-STATUS             PIC XX.
       01  KSDS-STATUS           PIC XX.
       01  REC-COUNT             PIC 9(9) VALUE 0.
       PROCEDURE DIVISION.
COB
if [ "$mode" = load ]; then
cat <<'COB'
           OPEN INPUT PS-FILE
           IF PS-STATUS NOT = '00'
              DISPLAY 'OPEN PSFILE FAILED ' PS-STATUS UPON SYSERR
              STOP RUN RETURNING 12
           END-IF
           OPEN OUTPUT KSDS-FILE
           IF KSDS-STATUS NOT = '00'
              DISPLAY 'OPEN KSDSFILE FAILED ' KSDS-STATUS UPON SYSERR
              STOP RUN RETURNING 12
           END-IF
           PERFORM UNTIL PS-STATUS NOT = '00'
              READ PS-FILE
              IF PS-STATUS = '00'
                 WRITE KSDS-REC FROM PS-REC
                 IF KSDS-STATUS NOT = '00'
                    DISPLAY 'WRITE FAILED ' KSDS-STATUS ' AT RECORD '
                            REC-COUNT UPON SYSERR
                    STOP RUN RETURNING 12
                 END-IF
                 ADD 1 TO REC-COUNT
              END-IF
           END-PERFORM
           IF PS-STATUS NOT = '10'
              DISPLAY 'READ PSFILE FAILED ' PS-STATUS UPON SYSERR
              STOP RUN RETURNING 12
           END-IF
COB
else
cat <<'COB'
           OPEN INPUT KSDS-FILE
           IF KSDS-STATUS NOT = '00'
              DISPLAY 'OPEN KSDSFILE FAILED ' KSDS-STATUS UPON SYSERR
              STOP RUN RETURNING 12
           END-IF
           OPEN OUTPUT PS-FILE
           PERFORM UNTIL KSDS-STATUS NOT = '00'
              READ KSDS-FILE NEXT
              IF KSDS-STATUS = '00'
                 WRITE PS-REC FROM KSDS-REC
                 ADD 1 TO REC-COUNT
              END-IF
           END-PERFORM
           IF KSDS-STATUS NOT = '10'
              DISPLAY 'READ KSDSFILE FAILED ' KSDS-STATUS UPON SYSERR
              STOP RUN RETURNING 12
           END-IF
COB
fi
cat <<'COB'
           CLOSE PS-FILE KSDS-FILE
           STOP RUN.
COB

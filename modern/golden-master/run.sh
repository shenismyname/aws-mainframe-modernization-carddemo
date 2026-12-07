#!/usr/bin/env bash
# CardDemo batch golden-master harness (GnuCOBOL).
#
#   ./run.sh            build, run every job, write outputs to $GM_WORK/out
#   ./run.sh --check    ... then fail unless out/ is byte-identical to expected/
#   ./run.sh --update   ... then replace expected/ with out/
#
# The COBOL tree is never modified: sources are copied to $GM_WORK/src and the
# harness-only patches in patches/ are applied to that copy.
set -euo pipefail

GM=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
REPO=$(cd "$GM/../.." && pwd)
WORK=${GM_WORK:-$GM/work}
SRC=$WORK/src BIN=$WORK/bin LIB=$WORK/lib DATA=$WORK/data OUT=$WORK/out
MODE=${1:-run}

# Frozen clock: FUNCTION CURRENT-DATE and ACCEPT FROM DATE/TIME read this
# (the .00 matters: without it libcob takes the hundredths from the real clock).
# 2022-07-06 lies inside the TRANREPT JCL's report window (2022-01-01 to
# 2022-07-06), so the transactions POSTTRAN/INTCALC stamp appear in the report.
export COB_CURRENT_DATE=${COB_CURRENT_DATE:-"2022/07/06 12:00:00.00"}
export TZ=UTC LC_ALL=C
export COB_LIBRARY_PATH=$LIB
export COB_FILE_PATH=   # DD_* variables give every file an absolute path

# -fsign=EBCDIC: zoned signs as the samples hold them ('{' = +0, '}' = -0, ...)
COBC=(cobc -std=ibm -fsign=EBCDIC -I "$SRC/cpy" -I "$SRC/cpy-bms")
HLQ=AWS.M2.CARDDEMO

log() { printf '== %s\n' "$*" >&2; }

# ---------------------------------------------------------------- build ----
build() {
  log "build (sources from app/, patches from patches/)"
  rm -rf "$WORK"
  mkdir -p "$SRC" "$BIN" "$LIB" "$DATA" "$OUT"
  cp -r "$REPO/app/cbl" "$REPO/app/cpy" "$REPO/app/cpy-bms" "$SRC/"
  local p
  for p in "$GM"/patches/*.patch; do
    patch -s -d "$SRC" -p1 < "$p"
  done

  local f
  for f in "$GM"/stubs/*.cbl; do
    "${COBC[@]}" -m -o "$LIB/$(basename "${f%.cbl}").so" "$f"
  done
  # batch main programs, as EXEC PGM= runs them
  for f in CBACT01C CBACT02C CBACT03C CBCUS01C CBTRN02C CBTRN03C \
           CBSTM03A CBEXPORT CBIMPORT; do
    "${COBC[@]}" -x -o "$BIN/$f" "$SRC/cbl/$f".[cC][bB][lL]
  done
  # called subprograms; CBACT04C takes a PARM, so it runs under a wrapper
  for f in CBSTM03B CBACT04C; do
    "${COBC[@]}" -m -o "$LIB/$f.so" "$SRC/cbl/$f".[cC][bB][lL]
  done
  "${COBC[@]}" -x -o "$BIN/CBACT04C" "$GM/wrappers/CBACT04C.cbl"

  # name reclen keyoff keylen [altoff:altlen ...]   (IDCAMS DEFINE values)
  ksds ACCTDATA 300 0 11
  ksds CARDDATA 150 0 16 16:11
  ksds CUSTDATA 500 0 9
  ksds CARDXREF  50 0 16 25:11
  ksds TRANSACT 350 0 16
  ksds TCATBALF  50 0 17
  ksds DISCGRP   50 0 16
  ksds TRANTYPE  60 0 2
  ksds TRANCATG  60 0 6
  ksds TRXFL    350 0 32
  # CVEXPORT.cpy puts EXPORT-SEQUENCE-NUM at offset 27 (CBEXPORT.jcl says 28)
  ksds EXPORT   500 27 4
}

ksds() {
  local name=$1
  shift
  local mode
  for mode in load unload; do
    "$GM/tools/gen-ksds.sh" "$mode" "KSDS-$mode-$name" "$@" > "$WORK/ksds-$mode-$name.cbl"
    "${COBC[@]}" -x -o "$BIN/ksds-$mode-$name" "$WORK/ksds-$mode-$name.cbl"
  done
}

# ------------------------------------------------------------- datasets ----
# Datasets live in $DATA under their DSN; a GDG generation (+1) becomes
# DSN.GnnnnV00. PS datasets are fixed-length records with no line ends.

# ASCII sample -> fixed-length PS dataset (strip CR, pad with spaces to LRECL),
# which is what the JCL's REPRO input DD holds on the mainframe.
to_ps() { # in lrecl out
  tr -d '\r' < "$1" | awk -v n="$2" '{ printf "%-*.*s", n, n, $0 }' > "$3"
}

ksds_path() { echo "$DATA/$HLQ.$1.VSAM.KSDS"; }
# IDCAMS DELETE + DEFINE CLUSTER + REPRO INFILE(ps) OUTFILE(ksds)
repro_in() {
  local f
  f=$(ksds_path "$1")
  rm -f "$f" "$f".*
  DD_PSFILE=$2 DD_KSDSFILE=$f "$BIN/ksds-load-$1"
}
# IDCAMS REPRO INFILE(ksds) OUTFILE(ps)
repro_out() { DD_PSFILE=$2 DD_KSDSFILE=$(ksds_path "$1") "$BIN/ksds-unload-$1"; }

# DFSORT on fixed-length records: one record per line while sorting.
lines() { fold -w "$1" "$2"; [ -s "$2" ] && echo; return 0; }
unlines() { tr -d '\n'; }
# sortf LRECL OUT IN... -k ...: SORT FIELDS=(...) with keys as sort(1) -k
sortf() {
  local n=$1 out=$2 ins=() f
  shift 2
  while [ $# -gt 0 ] && [ "$1" != -- ]; do ins+=("$1"); shift; done
  shift
  for f in "${ins[@]}"; do lines "$n" "$f"; done |
    sort -s -t $'\x01' "$@" | unlines > "$out"
}

load_samples() {
  log "load app/data samples into the KSDS files"
  local a=$REPO/app/data/ASCII e=$REPO/app/data/EBCDIC
  to_ps "$a/acctdata.txt"  300 "$DATA/$HLQ.ACCTDATA.PS"
  to_ps "$a/carddata.txt"  150 "$DATA/$HLQ.CARDDATA.PS"
  to_ps "$a/custdata.txt"  500 "$DATA/$HLQ.CUSTDATA.PS"
  to_ps "$a/cardxref.txt"   50 "$DATA/$HLQ.CARDXREF.PS"
  to_ps "$a/dailytran.txt" 350 "$DATA/$HLQ.DALYTRAN.PS"
  to_ps "$a/tcatbal.txt"    50 "$DATA/$HLQ.TCATBALF.PS"
  to_ps "$a/discgrp.txt"    50 "$DATA/$HLQ.DISCGRP.PS"
  to_ps "$a/trantype.txt"   60 "$DATA/$HLQ.TRANTYPE.PS"
  to_ps "$a/trancatg.txt"   60 "$DATA/$HLQ.TRANCATG.PS"
  # TRANFILE.jcl seeds TRANSACT from DALYTRAN.PS.INIT, which exists only in
  # EBCDIC (one record, all DISPLAY fields), so cp037 -> ASCII is exact.
  iconv -f IBM037 -t ISO-8859-1 "$e/$HLQ.DALYTRAN.PS.INIT" > "$DATA/$HLQ.DALYTRAN.PS.INIT"

  local n
  for n in ACCTDATA CARDDATA CUSTDATA CARDXREF TCATBALF DISCGRP TRANTYPE TRANCATG; do
    repro_in "$n" "$DATA/$HLQ.$n.PS"
  done
  repro_in TRANSACT "$DATA/$HLQ.DALYTRAN.PS.INIT"
}

# ----------------------------------------------------------------- jobs ----
# step JOB STEP PGM [PARM=text] [DDNAME=path ...]: runs PGM with each DD as
# DD_<name>; SYSOUT (DISPLAY) goes to out/JOB/STEP.SYSOUT, the return code to
# out/JOB/RC.
step() {
  local job=$1 stp=$2 pgm=$3 rc=0 parm=()
  shift 3
  mkdir -p "$OUT/$job"
  local envs=() dd
  for dd in "$@"; do
    case $dd in
      PARM=*) parm=("${dd#PARM=}") ;;
      *) envs+=("DD_$dd") ;;
    esac
  done
  log "$job.$stp: $pgm ${parm[*]}"
  env "${envs[@]}" "$BIN/$pgm" "${parm[@]}" > "$OUT/$job/$stp.SYSOUT" 2> "$WORK/$job.$stp.SYSERR" || rc=$?
  echo "$stp $pgm RC=$rc" >> "$OUT/$job/RC"
  if [ -s "$WORK/$job.$stp.SYSERR" ]; then sed 's/^/   /' "$WORK/$job.$stp.SYSERR" >&2; fi
  return 0
}

# Copy a dataset into the job's outputs under its DSN.
keep() { cp "$DATA/$HLQ.$2" "$OUT/$1/$HLQ.$2"; }

job_READACCT() {
  step READACCT STEP05 CBACT01C \
    ACCTFILE="$(ksds_path ACCTDATA)" \
    OUTFILE="$DATA/$HLQ.ACCTDATA.PSCOMP" \
    ARRYFILE="$DATA/$HLQ.ACCTDATA.ARRYPS" \
    VBRCFILE="$DATA/$HLQ.ACCTDATA.VBPS"
  keep READACCT ACCTDATA.PSCOMP
  keep READACCT ACCTDATA.ARRYPS
  keep READACCT ACCTDATA.VBPS
}

job_READCARD() { step READCARD STEP05 CBACT02C CARDFILE="$(ksds_path CARDDATA)"; }
job_READCUST() { step READCUST STEP05 CBCUS01C CUSTFILE="$(ksds_path CUSTDATA)"; }
job_READXREF() { step READXREF STEP05 CBACT03C XREFFILE="$(ksds_path CARDXREF)"; }

job_POSTTRAN() {
  step POSTTRAN STEP15 CBTRN02C \
    TRANFILE="$(ksds_path TRANSACT)" \
    DALYTRAN="$DATA/$HLQ.DALYTRAN.PS" \
    XREFFILE="$(ksds_path CARDXREF)" \
    DALYREJS="$DATA/$HLQ.DALYREJS.G0001V00" \
    ACCTFILE="$(ksds_path ACCTDATA)" \
    TCATBALF="$(ksds_path TCATBALF)"
  keep POSTTRAN DALYREJS.G0001V00
}

job_INTCALC() {
  step INTCALC STEP15 CBACT04C PARM=2022071800 \
    TCATBALF="$(ksds_path TCATBALF)" \
    XREFFILE="$(ksds_path CARDXREF)" \
    ACCTFILE="$(ksds_path ACCTDATA)" \
    DISCGRP="$(ksds_path DISCGRP)" \
    TRANSACT="$DATA/$HLQ.SYSTRAN.G0001V00"
  keep INTCALC SYSTRAN.G0001V00
}

job_TRANBKP() {
  mkdir -p "$OUT/TRANBKP"
  log "TRANBKP: REPRO TRANSACT -> TRANSACT.BKUP(+1); DELETE/DEFINE TRANSACT"
  repro_out TRANSACT "$DATA/$HLQ.TRANSACT.BKUP.G0001V00"
  : > "$WORK/empty"
  repro_in TRANSACT "$WORK/empty"
  keep TRANBKP TRANSACT.BKUP.G0001V00
}

job_COMBTRAN() {
  mkdir -p "$OUT/COMBTRAN"
  log "COMBTRAN: SORT BKUP(0)+SYSTRAN(0) FIELDS=(1,16,CH,A); REPRO -> TRANSACT"
  sortf 350 "$DATA/$HLQ.TRANSACT.COMBINED.G0001V00" \
    "$DATA/$HLQ.TRANSACT.BKUP.G0001V00" "$DATA/$HLQ.SYSTRAN.G0001V00" -- -k1.1,1.16
  repro_in TRANSACT "$DATA/$HLQ.TRANSACT.COMBINED.G0001V00"
  keep COMBTRAN TRANSACT.COMBINED.G0001V00
}

TRANREPT_START=2022-01-01 TRANREPT_END=2022-07-06   # TRANREPT.jcl SYMNAMES
job_TRANREPT() {
  mkdir -p "$OUT/TRANREPT"
  log "TRANREPT: REPRO TRANSACT -> BKUP(+1); SORT INCLUDE proc date in range"
  local bk=$DATA/$HLQ.TRANSACT.BKUP.G0002V00
  repro_out TRANSACT "$bk"
  lines 350 "$bk" |
    awk -v s="$TRANREPT_START" -v e="$TRANREPT_END" \
      '{ d = substr($0, 305, 10) } d >= s && d <= e' |
    sort -s -t $'\x01' -k1.263,1.278 | unlines > "$DATA/$HLQ.TRANSACT.DALY.G0001V00"
  printf '%-80s' "$TRANREPT_START $TRANREPT_END" > "$DATA/$HLQ.DATEPARM"
  step TRANREPT STEP10R CBTRN03C \
    TRANFILE="$DATA/$HLQ.TRANSACT.DALY.G0001V00" \
    CARDXREF="$(ksds_path CARDXREF)" \
    TRANTYPE="$(ksds_path TRANTYPE)" \
    TRANCATG="$(ksds_path TRANCATG)" \
    DATEPARM="$DATA/$HLQ.DATEPARM" \
    TRANREPT="$DATA/$HLQ.TRANREPT.G0001V00"
  keep TRANREPT TRANSACT.DALY.G0001V00
  keep TRANREPT TRANREPT.G0001V00
}

job_CREASTMT() {
  mkdir -p "$OUT/CREASTMT"
  log "CREASTMT: SORT TRANSACT by card+id, OUTREC card first; REPRO -> TRXFL"
  local seq=$DATA/$HLQ.TRXFL.SEQ
  repro_out TRANSACT "$WORK/transact.ps"
  # SORT FIELDS=(263,16,CH,A,1,16,CH,A)
  # OUTREC FIELDS=(1:263,16,17:1,262,279:279,50), padded to LRECL=350
  lines 350 "$WORK/transact.ps" | sort -s -t $'\x01' -k1.263,1.278 -k1.1,1.16 |
    awk '{ printf "%-350s", substr($0, 263, 16) substr($0, 1, 262) substr($0, 279, 50) }' > "$seq"
  f=$(ksds_path TRXFL); rm -f "$f" "$f".*
  DD_PSFILE=$seq DD_KSDSFILE=$f "$BIN/ksds-load-TRXFL"
  step CREASTMT STEP040 CBSTM03A \
    TRNXFILE="$f" \
    XREFFILE="$(ksds_path CARDXREF)" \
    ACCTFILE="$(ksds_path ACCTDATA)" \
    CUSTFILE="$(ksds_path CUSTDATA)" \
    STMTFILE="$DATA/$HLQ.STATEMNT.PS" \
    HTMLFILE="$DATA/$HLQ.STATEMNT.HTML"
  keep CREASTMT STATEMNT.PS
  keep CREASTMT STATEMNT.HTML
}

job_CBEXPORT() {
  local f
  f=$DATA/$HLQ.EXPORT.DATA; rm -f "$f" "$f".*
  step CBEXPORT STEP02 CBEXPORT \
    CUSTFILE="$(ksds_path CUSTDATA)" \
    ACCTFILE="$(ksds_path ACCTDATA)" \
    XREFFILE="$(ksds_path CARDXREF)" \
    TRANSACT="$(ksds_path TRANSACT)" \
    CARDFILE="$(ksds_path CARDDATA)" \
    EXPFILE="$f"
  DD_PSFILE="$OUT/CBEXPORT/$HLQ.EXPORT.DATA" DD_KSDSFILE=$f "$BIN/ksds-unload-EXPORT"
}

job_CBIMPORT() {
  local o
  step CBIMPORT STEP01 CBIMPORT \
    EXPFILE="$DATA/$HLQ.EXPORT.DATA" \
    CUSTOUT="$DATA/$HLQ.CUSTDATA.IMPORT" \
    ACCTOUT="$DATA/$HLQ.ACCTDATA.IMPORT" \
    XREFOUT="$DATA/$HLQ.CARDXREF.IMPORT" \
    TRNXOUT="$DATA/$HLQ.TRANSACT.IMPORT" \
    CARDOUT="$DATA/$HLQ.CARDDATA.IMPORT" \
    ERROUT="$DATA/$HLQ.IMPORT.ERRORS"
  for o in CUSTDATA ACCTDATA CARDXREF TRANSACT CARDDATA; do keep CBIMPORT "$o.IMPORT"; done
  keep CBIMPORT IMPORT.ERRORS
}

# Final state of every KSDS, unloaded in key order.
job_UNLOAD() {
  mkdir -p "$OUT/UNLOAD"
  log "UNLOAD: every KSDS after the chain"
  local n
  for n in ACCTDATA CARDDATA CUSTDATA CARDXREF TRANSACT TCATBALF DISCGRP TRANTYPE TRANCATG; do
    repro_out "$n" "$OUT/UNLOAD/$HLQ.$n.PS"
  done
}

# Order of scripts/run_full_batch.sh after the data refresh, then the
# remaining batch jobs that run on that state.
JOBS=(READACCT READCARD READCUST READXREF POSTTRAN INTCALC TRANBKP COMBTRAN
      TRANREPT CREASTMT CBEXPORT CBIMPORT UNLOAD)

# ---------------------------------------------------------------- check ----
# The READ* programs DISPLAY every record they read: those lines, in order
# and with duplicates (CBACT03C/CBCUS01C display each record twice) folded,
# must equal the sample PS dataset the KSDS was loaded from.
check_dump() { # job step reclen ps
  local got=$WORK/$1.records want=$WORK/$1.sample
  awk -v n="$3" 'length($0) == n' "$OUT/$1/$2.SYSOUT" | uniq > "$got"
  { fold -w "$3" "$4"; echo; } > "$want"
  if cmp -s "$got" "$want"; then
    log "$1: $(wc -l < "$got") records dumped equal app/data/ASCII sample"
  else
    log "FAIL $1: dumped records differ from the sample"; diff "$want" "$got" | head -20 >&2
    return 1
  fi
}

check() {
  local rc=0
  check_dump READACCT STEP05 300 "$DATA/$HLQ.ACCTDATA.PS" || rc=1
  check_dump READCARD STEP05 150 "$DATA/$HLQ.CARDDATA.PS" || rc=1
  check_dump READCUST STEP05 500 "$DATA/$HLQ.CUSTDATA.PS" || rc=1
  check_dump READXREF STEP05  50 "$DATA/$HLQ.CARDXREF.PS" || rc=1
  if diff -rq "$GM/expected" "$OUT" > "$WORK/expected.diff"; then
    log "out/ is byte-identical to expected/"
  else
    log "FAIL: out/ differs from expected/ (run ./run.sh --update to accept)"
    head -40 "$WORK/expected.diff" >&2
    rc=1
  fi
  return $rc
}

# ----------------------------------------------------------------- main ----
build
load_samples
for j in "${JOBS[@]}"; do "job_$j"; done

case $MODE in
  run) log "outputs in $OUT" ;;
  --check) check ;;
  --update) rm -rf "$GM/expected"; cp -r "$OUT" "$GM/expected"; log "expected/ updated" ;;
  *) echo "usage: $0 [--check|--update]" >&2; exit 2 ;;
esac

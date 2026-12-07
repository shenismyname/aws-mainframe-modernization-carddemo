# COBOL golden-master harness

Runs the CardDemo batch programs under GnuCOBOL 3.1.2 (BDB indexed files) on
the `app/data` samples with a frozen clock, and keeps every output in
`expected/` so the Java ports can be compared with them byte for byte.

```
./run.sh            # build into work/, run all jobs, outputs in work/out
./run.sh --check    # also fail unless work/out == expected/ (what CI runs)
./run.sh --update   # replace expected/ with work/out
```

`--check` first verifies that READACCT/READCARD/READCUST/READXREF dump each
record exactly as the sample file holds it, then compares the whole tree.

## What runs

| Job | Steps | Kept in `expected/<JOB>/` |
|-----|-------|---------------------------|
| READACCT/READCARD/READCUST/READXREF | CBACT01C, CBACT02C, CBCUS01C, CBACT03C | SYSOUT, CBACT01C PSCOMP/ARRYPS/VBPS |
| POSTTRAN | CBTRN02C | SYSOUT, DALYREJS |
| INTCALC | CBACT04C `PARM='2022071800'` | SYSOUT, SYSTRAN |
| TRANBKP | REPRO TRANSACT to BKUP, redefine TRANSACT | BKUP |
| COMBTRAN | SORT BKUP+SYSTRAN on 1,16; REPRO to TRANSACT | COMBINED |
| TRANREPT | REPRO, SORT/INCLUDE 2022-01-01..2022-07-06, CBTRN03C | DALY, TRANREPT report |
| CREASTMT | SORT/OUTREC to TRXFL, CBSTM03A + CBSTM03B | STATEMNT.PS, STATEMNT.HTML |
| CBEXPORT/CBIMPORT | export all masters, import them back | EXPORT.DATA, *.IMPORT, IMPORT.ERRORS |
| UNLOAD | every KSDS after the chain | one PS file per KSDS |

Each job directory also has `RC` (step return codes). Datasets are named by
DSN; GDG generations become `.G0001V00`; PS files are fixed-length records
with no line ends, as on the mainframe.

## Mainframe stand-ins

- IDCAMS DEFINE/REPRO: `tools/gen-ksds.sh` generates a COBOL loader/unloader
  per KSDS (keys from the DEFINE CLUSTER statements).
- DFSORT: `sort -s` on character positions, `awk` for INCLUDE/OUTREC.
- PARM: `wrappers/CBACT04C.cbl` passes the command line as the PARM area.
- LE/assembler: `stubs/CEE3ABD.cbl` (abend, RC 16) and `stubs/COBDATFT.cbl`
  (port of `app/asm/COBDATFT.asm`).
- EBCDIC-only input: `DALYTRAN.PS.INIT` (seed of TRANSACT) is converted from
  cp037; all its fields are DISPLAY.

## Harness-only patches (`patches/`, applied to a copy in `work/src`)

- `CUSTREC-tabs.patch`: tabs pushed the PIC clauses past column 72.
- `CBSTM03A-no-tiot.patch`: drops the z/OS PSA/TCB/TIOT walk that only
  DISPLAYs the job's DD names.
- `CBEXPORT-fd-key.patch`, `CBIMPORT-fd-key.patch`: RECORD KEY named a
  working-storage field; the FD now defines it at the CVEXPORT.cpy offset 27
  (CBEXPORT.jcl defines `KEYS(4 28)`).

## Choices and known differences from z/OS

- `COB_CURRENT_DATE=2022/07/06 12:00:00.00`, inside TRANREPT's date window.
- `-fsign=EBCDIC`: zoned signs as the samples hold them (`{`, `A`..`I`, `}`,
  `J`..`R`); without it the first DISPLAY of a signed field rewrites it.
- DISPLAY of a signed numeric item shows GnuCOBOL's form (`000000019400+`),
  not the z/OS overpunch; the Java ports reproduce the harness.
- Not run: PRTCATBL (SORT-only report, its OUTREC is longer than its
  LRECL=40), TRANIDX (AIX for CICS), CBTRN01C (no JCL), CSUTLDTC (online only).

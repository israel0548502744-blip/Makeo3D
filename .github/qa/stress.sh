#!/bin/bash
# Runs on the emulator (CI): seeds projects, runs the in-app stress test, then random-tap
# (monkey) sessions. Writes out/summary.txt and logs; exit code stays 0, the summary says PASS/FAIL.
set -u
PKG=com.triposr.mobile
ACT=$PKG/.MainActivity
OUT=${OUT:-out}
mkdir -p "$OUT"
fails=0
note() { echo "$*" | tee -a "$OUT/summary.txt"; }

adb install -r -g "${APK:-android/app/build/outputs/apk/github/debug/app-github-debug.apk}" || { note "FAIL: install"; exit 0; }
adb logcat -b all -c
adb root >/dev/null 2>&1; sleep 3
# Let the freshly booted emulator settle, so its own start-up load is not blamed on the app.
sleep 60

wait_log() { # pattern timeout-seconds
  for _ in $(seq "$2"); do
    adb logcat -d -s TripoSR:I | grep -q "$1" && return 0
    sleep 1
  done
  return 1
}
alive() { adb shell pidof $PKG >/dev/null 2>&1; }
check_crash() { # stage: the crash buffer, ANRs, and any death of the app during the stage
  adb logcat -d > "$OUT/logcat_$1.txt"
  adb logcat -b crash -d > "$OUT/crashbuf_$1.txt"
  : > "$OUT/crash_$1.txt"
  grep -q "$PKG" "$OUT/crashbuf_$1.txt" && cat "$OUT/crashbuf_$1.txt" >> "$OUT/crash_$1.txt"
  grep -E "ANR in $PKG|Process $PKG \(pid [0-9]+\) has died|lowmemorykiller.*$PKG|lmkd.*$PKG" "$OUT/logcat_$1.txt" >> "$OUT/crash_$1.txt"
  if grep -q "ANR in $PKG" "$OUT/crash_$1.txt"; then
    mkdir -p "$OUT/anr_$1"; for f in $(adb shell ls /data/anr/ 2>/dev/null); do adb shell cat "/data/anr/$f" > "$OUT/anr_$1/$f" 2>/dev/null; done
    adb shell rm -f "/data/anr/*" 2>/dev/null
  fi
  if [ -s "$OUT/crash_$1.txt" ]; then
    note "FAIL [$1]: crash, ANR or the app died"; head -60 "$OUT/crash_$1.txt" | tee -a "$OUT/summary.txt"; fails=$((fails+1))
    note "last actions:"; grep "TripoSR" "$OUT/logcat_$1.txt" | tail -25 >> "$OUT/summary.txt"
  else
    note "PASS [$1]"
  fi
}
restart() { # [extra am args]
  adb shell am force-stop $PKG; sleep 2
  adb logcat -b all -c
  adb shell am start -n $ACT "$@"
}

note "=== Videos for sharing ==="
adb shell am start -n $ACT --ez qa_video true
wait_log "QA videos done" 400 || note "the videos did not finish"
adb logcat -d -s TripoSR:I | grep "QA video" | tee -a "$OUT/summary.txt"
for v in before_after turn; do
  adb pull "/sdcard/Android/data/$PKG/files/$v.mp4" "$OUT/$v.mp4" >/dev/null 2>&1 || { note "FAIL: no $v.mp4"; fails=$((fails+1)); }
done
check_crash videos
if [ "${STAGES:-all}" = videos ]; then
  if [ $fails -eq 0 ]; then note "RESULT: PASS (videos only)"; else note "RESULT: FAIL"; fi
  exit 0
fi
restart

note "=== Seed 12 projects (32k to 520k triangles) ==="
adb shell am start -n $ACT --ei qa_seed 12
wait_log "QA seed done" 600 || note "seed did not finish in 10 min"
sleep 5
check_crash seed

note "=== In-app stress test: 3 rounds ==="
restart --ei qa_stress 3
if wait_log "QA stress result" 1500; then
  adb logcat -d -s TripoSR:I | grep "QA stress result\|STRESS done" | tee -a "$OUT/summary.txt"
else
  note "stress test did not finish (alive: $(alive && echo yes || echo no))"
fi
adb logcat -d -s TripoSR:I | grep "STRESS" > "$OUT/stress_steps.txt"
# What stays in memory after the test (back on the projects screen): a heap dump, summarized.
adb logcat -d -s TripoSR:I | grep "Screen:\|Back to" | tail -5 > "$OUT/screen_at_dump.txt"
adb shell am dumpheap $PKG /data/local/tmp/after.hprof; sleep 8
adb pull /data/local/tmp/after.hprof "$OUT/after_raw.hprof" >/dev/null 2>&1 && \
  "$ANDROID_HOME/platform-tools/hprof-conv" "$OUT/after_raw.hprof" "$OUT/after.hprof" && \
  python3 .github/qa/hprof_stats.py "$OUT/after.hprof" > "$OUT/heap_after_stress.txt" 2>&1; \
  python3 .github/qa/hprof_stats.py "$OUT/after.hprof" paths > "$OUT/heap_paths.txt" 2>&1
rm -f "$OUT"/*.hprof
adb shell dumpsys meminfo $PKG > "$OUT/meminfo_after_stress.txt"
check_crash stress

for seed in 11 22 33 44 55 66; do
  note "=== Monkey seed $seed: 2500 random taps/swipes ==="
  restart; sleep 4
  adb shell monkey -p $PKG -s $seed --throttle 120 --pct-syskeys 0 --pct-appswitch 2 \
    --ignore-security-exceptions -v 2500 > "$OUT/monkey_$seed.txt" 2>&1
  tail -3 "$OUT/monkey_$seed.txt" >> "$OUT/summary.txt"
  adb logcat -d -s TripoSR:I | grep -E "Tap |Screen:" | tail -60 > "$OUT/actions_$seed.txt"
  check_crash "monkey_$seed"
done

if [ $fails -eq 0 ]; then note "RESULT: PASS"; else note "RESULT: FAIL ($fails stages)"; fi

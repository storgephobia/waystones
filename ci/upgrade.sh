#!/usr/bin/env bash
# Usage: ci/upgrade.sh                 upgrade from the release $TAG (default: the newest one) to the jar under test
#        ci/upgrade.sh --list <mode>   print the release tags to test, oldest first: newest | spread (oldest, middle, newest) | all
# Env: MC_VERSION, JAR (new jar), GH_TOKEN, REPO (owner/repo, default $GITHUB_REPOSITORY), TAG,
#      OLD_FAILURE_IS_SKIP=1 (an old release that cannot start on this Minecraft version is a warning, exit 78, not a failure).
# The old release jar starts once and stops (ci/smoke.sh mode oldjar); the new jar replaces it and starts on the same folder.
# Checked: it enables and answers `ww waystones status`, no config key was lost (ci/lostkeys.py), config.yml.backup-v<old> exists when
# config_version rose, a database backup exists, no ERROR/Exception and no unexplained WARN, clean disable line.
# Exit 78 = nothing to test against (no release, no server build, old release not startable and OLD_FAILURE_IS_SKIP=1).
set -u
REPO="${REPO:-${GITHUB_REPOSITORY:-}}"

list_tags() {   # all published (non-draft) release tags, oldest first
  gh release list --repo "$REPO" --limit 100 --json tagName,publishedAt,isDraft \
    --jq 'map(select(.isDraft | not)) | sort_by(.publishedAt) | .[].tagName' 2>/dev/null
}
pick_tags() {   # $1 = newest|spread|all, tags on stdin
  local all=() t; while IFS= read -r t; do [ -n "$t" ] && all+=("$t"); done
  local n=${#all[@]}; [ "$n" -gt 0 ] || return 0
  case "$1" in
    all) printf '%s\n' "${all[@]}" ;;
    spread) printf '%s\n' "${all[0]}" "${all[$(((n - 1) / 2))]}" "${all[$((n - 1))]}" | awk '!seen[$0]++' ;;
    *) printf '%s\n' "${all[$((n - 1))]}" ;;
  esac
}
if [ "${1:-}" = "--list" ]; then
  [ -n "$REPO" ] || { echo "REPO is not set" >&2; exit 1; }
  list_tags | pick_tags "${2:-newest}"; exit 0
fi

MC="${MC_VERSION:?set MC_VERSION}"; ROOT="$PWD"; [ -n "$REPO" ] || { echo "FAIL: REPO is not set"; exit 1; }
NEW="$(realpath "${JAR:-$(ls build/libs/Waystones-*.jar | head -1)}")"
TAG="${TAG:-$(list_tags | pick_tags newest)}"
[ -n "$TAG" ] && [ "$TAG" != none ] || { echo "::warning::no release to upgrade from"; exit 78; }
SAFE=$(printf '%s' "$TAG" | tr -c 'A-Za-z0-9._-' '_'); RUN="$ROOT/run/upgrade-$SAFE"
rm -rf "$RUN" "$ROOT/run/paper-oldjar"; mkdir -p "$RUN/old"
skip_or_fail() {   # $1 = message
  if [ "${OLD_FAILURE_IS_SKIP:-0}" = 1 ]; then echo "::warning::$1 (release $TAG, skipped)"; exit 78; fi
  echo "FAIL: $1"; exit 1
}
# 1. The release jar (any .jar asset that is not a sources/javadoc one)
# RELEASE_CACHE (a folder, kept between runs by the workflow) holds the jars already fetched: a push no longer adds a GitHub
# download of the same release every time (those downloads show up in the release's download count).
CACHED="${RELEASE_CACHE:+$RELEASE_CACHE/$SAFE}"
if [ -n "$CACHED" ] && ls "$CACHED"/*.jar >/dev/null 2>&1; then
  cp "$CACHED"/*.jar "$RUN/old/" && echo "release $TAG: jar taken from the cache, no GitHub download"
else
  gh release download "$TAG" --repo "$REPO" --pattern '*.jar' --dir "$RUN/old" 2>/dev/null || { echo "::warning::release $TAG has no jar asset"; exit 78; }
  if [ -n "$CACHED" ]; then mkdir -p "$CACHED" && cp "$RUN"/old/*.jar "$CACHED/" 2>/dev/null; echo "release $TAG: downloaded from GitHub and cached"; fi
fi
OLD=$(ls "$RUN/old"/*.jar 2>/dev/null | grep -vE -- '-(sources|javadoc|plain)\.jar$' | head -1)
[ -n "$OLD" ] || { echo "::warning::release $TAG has no plugin jar"; exit 78; }
echo "upgrading from $TAG ($(basename "$OLD")) to $(basename "$NEW")"
# 2. Start and stop the old release. smoke.sh wipes and fills run/paper-oldjar; that folder becomes the base for the new jar
JAR="$OLD" MC_VERSION="$MC" bash "$ROOT/ci/smoke.sh" paper oldjar; rc=$?
[ "$rc" = 78 ] && exit 78
[ "$rc" = 0 ] || skip_or_fail "the old release $TAG did not start and stop cleanly"
BASE="$ROOT/run/paper-oldjar"; cd "$BASE" || exit 1
OLDCFG=""; for d in Waystones WaystoneWarps; do [ -z "$OLDCFG" ] && [ -f "plugins/$d/config.yml" ] && OLDCFG="plugins/$d/config.yml"; done
[ -n "$OLDCFG" ] || skip_or_fail "the old release $TAG wrote no config.yml"
cp "$OLDCFG" "$RUN/config.old.yml"
# The new jar takes the OLD jar's file name, exactly as the update folder does on a real auto-update: the plugin must then rename
# its running jar and a `ww reload` afterwards must still find its language/config files (1.9.2 bug).
OLDNAME=$(basename "$OLD"); NEWVER=$(sed -n 's/^projectVersion=//p' "$ROOT/gradle.properties" | head -1)
EXPECT_RENAME=0
[[ "$OLDNAME" =~ ^Waystones-[0-9]+(\.[0-9]+)+\.jar$ ]] && [ "$OLDNAME" != "Waystones-$NEWVER.jar" ] && EXPECT_RENAME=1
rm -f plugins/*.jar; cp "$NEW" "plugins/$OLDNAME" || { echo "FAIL: could not copy the new jar"; exit 1; }
# 3. Start the new jar on that folder, ask it two things, stop it
rm -f in; mkfifo in; exec 3<>in; FAIL=0
java -Xmx1G -Dterminal.jline=false -Dterminal.ansi=false -jar server.jar nogui <&3 > upgrade.log 2>&1 &
PID=$!; T=0
until grep -q "WaystoneWarps has been Enabled" upgrade.log && grep -q 'Done (' upgrade.log; do
  kill -0 "$PID" 2>/dev/null || { echo "FAIL: new jar did not enable after the upgrade from $TAG"; tail -40 upgrade.log; exit 1; }
  [ "$T" -ge 300 ] && { echo "FAIL: timeout"; kill "$PID"; exit 1; }; sleep 2; T=$((T + 2))
done
send() {   # $1 = command: wait for log growth, then ~1.5 s quiet (cap 20 s); the new lines go to $OUT
  local before last now ticks=0 quiet=0; before=$(wc -l < upgrade.log); last=$before; echo "$1" >&3
  while [ "$ticks" -lt 200 ]; do
    sleep 0.1; ticks=$((ticks + 1)); now=$(wc -l < upgrade.log)
    if [ "$now" -gt "$before" ]; then if [ "$now" -eq "$last" ]; then quiet=$((quiet + 1)); else quiet=0; last=$now; fi; [ "$quiet" -ge 15 ] && break; fi
  done
  OUT=$(tail -n +"$((before + 1))" upgrade.log)
}
send "ww waystones status"
grep -qF "Waystones status" <<< "$OUT" || { echo "FAIL: 'ww waystones status' printed no status header after the upgrade. It printed:"; echo "${OUT:-<nothing>}" | tail -10; FAIL=1; }
send "ww reload"
grep -qF "Config and language files reloaded." <<< "$OUT" && ! grep -qF "Failed to reload settings" upgrade.log || { echo "FAIL: 'ww reload' after the upgrade did not report success. It printed:"; echo "${OUT:-<nothing>}" | tail -10; FAIL=1; }
echo stop >&3; T=0
while kill -0 "$PID" 2>/dev/null; do [ "$T" -ge 90 ] && { echo "FAIL: server did not stop"; kill -9 "$PID"; FAIL=1; break; }; sleep 2; T=$((T + 2)); done
wait "$PID" 2>/dev/null; exec 3>&-
grep -q "WaystoneWarps has been Disabled" upgrade.log || { echo "FAIL: no clean disable line in upgrade.log"; FAIL=1; }
# 4. Checks
NEWCFG=plugins/Waystones/config.yml
[ -f "$NEWCFG" ] || { echo "FAIL: no $NEWCFG after the upgrade"; exit 1; }
python3 "$ROOT/ci/lostkeys.py" "$RUN/config.old.yml" "$NEWCFG" "$ROOT/src/main/kotlin/dev/mizarc/waystonewarps/infrastructure/config/IntegrationConfigMigration.kt" || FAIL=1
OV=$(sed -n 's/^config_version: *//p' "$RUN/config.old.yml"); NV=$(sed -n 's/^config_version: *//p' "$NEWCFG")
if [ "${OV:-0}" != "$NV" ]; then
  ls plugins/Waystones/config.yml.backup-v* >/dev/null 2>&1 || { echo "FAIL: config_version ${OV:-none} -> $NV but no config.yml.backup-v* file"; FAIL=1; }
fi
if [ "$EXPECT_RENAME" = 1 ]; then
  { [ -f "plugins/Waystones-$NEWVER.jar" ] && [ ! -e "plugins/$OLDNAME" ] && grep -qF "Renamed the plugin file $OLDNAME to Waystones-$NEWVER.jar" upgrade.log; } || { echo "FAIL: the plugin did not rename $OLDNAME to Waystones-$NEWVER.jar after the upgrade (plugins/: $(ls plugins | tr '\n' ' '))"; FAIL=1; }
else
  echo "NOTE: the release jar is called '$OLDNAME', so no rename was expected; the rename-then-reload check was skipped"
fi
[ -f plugins/Waystones/lang/defaults/zh_cn.properties ] || { echo "FAIL: lang/defaults/zh_cn.properties was not written"; FAIL=1; }
ls plugins/Waystones/backups/* >/dev/null 2>&1 || { echo "FAIL: no database backup file in plugins/Waystones/backups"; FAIL=1; }
python3 "$ROOT/ci/seeded_check.py" log upgrade.log "$ROOT/ci/smoke-allowed-warnings.txt" || { echo "FAIL: problem lines after the upgrade (strict log + WARN check)"; FAIL=1; }
[ -n "${GITHUB_STEP_SUMMARY:-}" ] && echo "- upgrade from \`$TAG\` (config_version ${OV:-none} -> $NV): $([ "$FAIL" = 0 ] && echo OK || echo FAILED)" >> "$GITHUB_STEP_SUMMARY"
[ "$FAIL" = 0 ] && echo "upgrade from $TAG OK" || echo "upgrade from $TAG FAILED (logs in $BASE)"
exit "$FAIL"

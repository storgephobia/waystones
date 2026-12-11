#!/usr/bin/env bash
# Usage: ci/fetch_via.sh <plugins-dir> <mc-version>   ViaVersion + ViaBackwards from Modrinth (H8).
# Per project: the newest RELEASE build tagged for <mc-version> (attempt "exact"); else the newest release build for the paper/spigot/bukkit
# loaders ("newest"); else the newest build of any kind ("any"). The attempt used is written down, never hidden.
# Writes <plugins-dir>/VIA-MANIFEST.txt: "<slug><TAB><file><TAB><version><TAB><attempt><TAB><game versions>".
# Exit 78 + a ::warning:: with the reason when a jar cannot be had (nothing is silently skipped). Same style as ci/fetch_plugins.sh.
set -u
DIR="${1:?dir}"; MC="${2:?minecraft version}"; mkdir -p "$DIR"
UA="Waystones-CI (github actions)"; MAN="$DIR/VIA-MANIFEST.txt"; : > "$MAN"
LOADERS='loaders=%5B%22paper%22,%22spigot%22,%22bukkit%22%5D'
# stdin: Modrinth version list (newest first); prints "<url>\t<version>\t<game versions>\t<file name>" of the newest release, else of the first entry
PICK='
import sys, json
try: v = json.load(sys.stdin)
except Exception: v = []
v = [x for x in v if x.get("files")]
best = ([x for x in v if x.get("version_type") == "release"] or v or [None])[0]
if best:
    f = next((f for f in best["files"] if f.get("primary")), best["files"][0])
    print("\t".join([f["url"], str(best.get("version_number", "?")), ",".join(best.get("game_versions", [])[-4:]), f["filename"]]))'
fail=0; reasons=""
fetch_one() {   # $1 = Modrinth slug
  local slug="$1" attempt query json line url ver gv name
  for attempt in exact newest any; do
    case "$attempt" in
      exact)  query="game_versions=%5B%22$MC%22%5D&$LOADERS" ;;
      newest) query="$LOADERS" ;;
      any)    query="" ;;
    esac
    json=$(curl -fsSL -A "$UA" "https://api.modrinth.com/v2/project/$slug/version?$query") || continue
    line=$(printf '%s' "$json" | python3 -c "$PICK" 2>/dev/null)
    [ -n "$line" ] || continue
    IFS=$'\t' read -r url ver gv name <<< "$line"
    if curl -fsSL -A "$UA" -o "$DIR/$name" "$url"; then
      echo "got $slug $ver ($attempt; game versions $gv)"
      printf '%s\t%s\t%s\t%s\t%s\n' "$slug" "$name" "$ver" "$attempt" "$gv" >> "$MAN"; return 0
    fi
    rm -f "$DIR/$name"
  done
  echo "note: no $slug build could be fetched"; fail=1; reasons="$reasons $slug"
}
fetch_one viaversion
fetch_one viabackwards
if [ "$fail" = 1 ]; then echo "::warning::Via not available for $MC (Modrinth gave no usable build for:$reasons)"; exit 78; fi
ls -l "$DIR"/*.jar

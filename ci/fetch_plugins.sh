#!/usr/bin/env bash
# Usage: ci/fetch_plugins.sh <plugins-dir> <mc-version> [paper|folia]   Best-effort download of the optional plugins. A miss is a warning, never a failure.
# Writes <plugins-dir>/MANIFEST.txt, one line per slug: "<slug><TAB>got|missed<TAB><source>" (ci/smoke.sh prints it and checks how many really enabled).
set -u
DIR="${1:?dir}"; MC="${2:?minecraft version}"; SRV="${3:-paper}"; mkdir -p "$DIR"
UA="Waystones-CI (github actions)"
MAN="$DIR/MANIFEST.txt"; : > "$MAN"
record() { printf '%s\t%s\t%s\n' "$1" "$2" "$3" >> "$MAN"; }
# Modrinth: newest file of a project for this game version; $1 slug. One project can hold SEVERAL jars per release (BlueMap ships
# "<ver>-paper" tagged folia/paper/purpur AND a spigot jar tagged bukkit/spigot): the first match is not always the right one.
# Candidates are ranked by the server under test ($SRV: a version tagged for it first, newest first inside each group), the PRIMARY
# file of each is used, and on Folia the first jar that really declares `folia-supported: true` wins. If none does, the first
# download is kept so ci/smoke.sh lists it under "Not loaded on Folia" instead of the plugin silently vanishing.
folia_ok() { unzip -p "$1" paper-plugin.yml plugin.yml 2>/dev/null | grep -qiE '^folia-supported:[[:space:]]*true'; }
rank_candidates() {   # stdin = Modrinth version list; stdout = "<url><TAB><loaders>", best first
  SRV="$SRV" python3 -c '
import sys, json, os
srv = os.environ.get("SRV", "paper")
try: vs = json.load(sys.stdin)
except Exception: vs = []
vs = [v for v in vs if isinstance(v, dict) and v.get("files")]
vs.sort(key=lambda v: 0 if srv in (v.get("loaders") or []) else 1)   # stable: newest first stays inside each group
for v in vs[:6]:
    fs = [f for f in v["files"] if str(f.get("filename", "")).endswith(".jar")] or v["files"]
    f = next((f for f in fs if f.get("primary")), fs[0])
    print("%s\t%s" % (f["url"], ",".join(v.get("loaders") or [])))
' 2>/dev/null
}
modrinth() {
  local list url loaders first="" tmp="$DIR/.$1.candidate"
  list=$(curl -fsSL -A "$UA" "https://api.modrinth.com/v2/project/$1/version?game_versions=%5B%22$MC%22%5D&loaders=%5B%22paper%22,%22folia%22,%22spigot%22,%22bukkit%22%5D" | rank_candidates)
  while IFS=$'\t' read -r url loaders; do
    [ -n "$url" ] || continue
    curl -fsSL -A "$UA" -o "$tmp" "$url" || continue
    if [ "$SRV" != folia ] || folia_ok "$tmp"; then mv "$tmp" "$DIR/$1.jar"; echo "got $1 ($loaders)"; record "$1" got modrinth; return; fi
    [ -n "$first" ] || { first="$DIR/.$1.first"; mv "$tmp" "$first"; }   # not folia-capable: remember, try the next candidate
    echo "note: $1 file ($loaders) does not declare folia-supported: true, trying the next one"
  done <<< "$list"
  rm -f "$tmp"
  if [ -n "$first" ]; then mv "$first" "$DIR/$1.jar"; echo "got $1 (no folia-capable file)"; record "$1" got modrinth
  else rm -f "$DIR/$1.jar"; echo "note: could not fetch $1 for $MC"; record "$1" missed modrinth; fi
}
# Hangar (PaperMC): newest release PAPER download; $1 = slug
hangar() {
  local name="${1##*/}" ver; ver=$(curl -fsSL -A "$UA" "https://hangar.papermc.io/api/v1/projects/$name/latestrelease" 2>/dev/null)
  if [ -n "$ver" ] && curl -fsSL -A "$UA" -o "$DIR/$name.jar" "https://hangar.papermc.io/api/v1/projects/$name/versions/$ver/PAPER/download"; then
    echo "got $name"; record "$name" got hangar
  else rm -f "$DIR/$name.jar"; echo "note: could not fetch $name from Hangar"; record "$name" missed hangar; fi
}
modrinth vault       # Vault (VaultUnlocked)
hangar PlaceholderAPI
modrinth plan        # Plan
modrinth worldguard
modrinth worldedit
modrinth dynmap
modrinth squaremap
modrinth bluemap
modrinth pl3xmap
modrinth towny
rm -f "$DIR"/.*.first "$DIR"/.*.candidate
echo "optional plugins: got $(grep -c '	got	' "$MAN") of $(wc -l < "$MAN")"
ls -l "$DIR"

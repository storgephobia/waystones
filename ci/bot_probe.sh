#!/usr/bin/env bash
# Usage: ci/bot_probe.sh   H8a probe: which headless client can join a Paper <MC_VERSION> server (offline mode, ViaVersion + ViaBackwards)?
# Env: MC_VERSION (required), VIA (yes|no, default yes), PROBE_SECONDS (per client, default 60), CLIENTS (default "node-fork mineflayer mcc mcc2-help"),
#      NODE_FORK_URL / NODE_FORK_SHA256 (optional pin) / NODE_FORK_VERSION (26.2), MINEFLAYER_VERSION (26.1), BOT_PORT (25599).
# No Waystones jar is needed: this only answers "does a client join". Result table: $RUN/probe.md (also the step summary). Always exits 0
# once the server started (a client that cannot join is the answer, not a failure); exit 1 = the server itself did not start.
set -u
MC="${MC_VERSION:?set MC_VERSION}"; ROOT="$PWD"; RUN="$ROOT/run/bot-probe"; CACHE="$ROOT/.cache/servers"
VIA="${VIA:-yes}"; SECS="${PROBE_SECONDS:-60}"; CLIENTS="${CLIENTS:-node-fork mineflayer mcc mcc2-help}"; PORT="${BOT_PORT:-25599}"
NODE_FORK_URL="${NODE_FORK_URL:-https://github.com/Complexity-ML/node-minecraft-protocol-26.2/releases/download/complexity-26.2.3/minecraft-protocol-complexity-26.2.3.tgz}"
NODE_FORK_VERSION="${NODE_FORK_VERSION:-26.2}"; MINEFLAYER_VERSION="${MINEFLAYER_VERSION:-26.1}"
UA="Waystones-CI (github actions)"
mkdir -p "$CACHE"; rm -rf "$RUN"; mkdir -p "$RUN/server/plugins" "$RUN/clients"; SUMMARY="$RUN/probe.md"
note() { echo "$*" >> "$SUMMARY"; }
note "## H8a bot probe (Paper $MC, Via: $VIA)"; note ""

# 1. Server jar (same fill API call as ci/smoke.sh)
SJAR="$CACHE/paper-$MC.jar"
if [ ! -s "$SJAR" ]; then
  URL=$(curl -fsSL -A "$UA" "https://fill.papermc.io/v3/projects/paper/versions/$MC/builds" | python3 -c '
import sys, json
b = json.load(sys.stdin)
b = [x for x in b if x.get("channel") in ("STABLE", "BETA", "ALPHA")]
print(b[0]["downloads"]["server:default"]["url"] if b else "")' 2>/dev/null)
  [ -n "${URL:-}" ] || { echo "::warning::no paper build for $MC"; note "No Paper build for $MC."; exit 78; }
  curl -fsSL -A "$UA" -o "$SJAR" "$URL" || exit 78
fi
cd "$RUN/server" || exit 1
cp "$SJAR" server.jar; echo "eula=true" > eula.txt
printf 'online-mode=false\nserver-port=%s\nspawn-protection=0\ngenerate-structures=false\nview-distance=4\nsimulation-distance=4\n' "$PORT" > server.properties

# 2. Via (a missing build is written into the table, the probe still runs: a client of the SAME version needs no Via)
VIA_STATE="not used"
if [ "$VIA" = yes ]; then
  if bash "$ROOT/ci/fetch_via.sh" "$RUN/server/plugins" "$MC" > "$RUN/fetch_via.log" 2>&1; then
    VIA_STATE="fetched: $(cut -f1,3,4 "$RUN/server/plugins/VIA-MANIFEST.txt" | tr '\t' ' ' | paste -sd ';' -)"
  else VIA_STATE="NOT available: $(grep -h 'warning' "$RUN/fetch_via.log" | head -1)"; fi
  cat "$RUN/fetch_via.log"
fi
note "Via: $VIA_STATE"; note ""

# 3. Start
rm -f in; mkfifo in; exec 3<>in
java -Xmx1G -Dterminal.jline=false -Dterminal.ansi=false -jar server.jar nogui <&3 > server.log 2>&1 &
SPID=$!; t=0
until grep -q 'Done (' server.log; do
  kill -0 "$SPID" 2>/dev/null || { echo "FAIL: server exited"; tail -40 server.log; note "FAIL: the server did not start."; exit 1; }
  [ "$t" -ge 300 ] && { echo "FAIL: no 'Done (' in 300 s"; tail -40 server.log; kill "$SPID"; note "FAIL: the server did not start in 300 s."; exit 1; }
  sleep 2; t=$((t + 2))
done
grep -E 'Via|Enabling' server.log | head -8
note "| client | name | joined | what the client and the server said |"; note "|---|---|---|---|"

# One attempt. $1 = client folder id, $2 = label for the table, $3 = player name, then the command (run in the client folder).
# Joined = the server logged "<name> joined the game".
attempt() {
  local cid="$1" id="$2" name="$3"; shift 3
  local dir="$RUN/clients/$cid" before after said
  before=$(grep -c "$name joined the game" "$RUN/server/server.log")
  ( cd "$dir" && timeout "$SECS" "$@" > client.log 2>&1 )
  after=$(grep -c "$name joined the game" "$RUN/server/server.log")
  said=$(grep -hE "PROBE|rror|xception|isconnect|ncompatible|utdated|nsupported|not supported" "$dir/client.log" | grep -v '^\s*at ' | head -3 | tr '\n|' ' /' | cut -c1-260)
  said="$said / server: $(grep -h "$name" "$RUN/server/server.log" | grep -vE 'joined the game|left the game' | head -2 | cut -c1-160 | tr '\n|' ' /')"
  if [ "$after" -gt "$before" ]; then note "| $id | $name | **yes** | $said |"; echo "PROBE $id: joined"; else note "| $id | $name | no | $said |"; echo "PROBE $id: NOT joined"; fi
  echo "--- $id client.log (tail)"; tail -15 "$dir/client.log"
}
skip() { note "| $1 | $2 | no | not attempted: $3 |"; echo "PROBE $1: not attempted ($3)"; }
JOIN_JS_BODY='
const [name, host, port, ver] = process.argv.slice(2);
function done(why) { console.log("PROBE " + why); setTimeout(() => process.exit(0), 500); }
'

for C in $CLIENTS; do
  d="$RUN/clients/$C"; mkdir -p "$d"
  case "$C" in
  node-fork)   # protocol-level client, 26.2 (protocol 776); a 26.4 server needs ViaBackwards
    if ! curl -fsSL -A "$UA" -o "$d/pkg.tgz" "$NODE_FORK_URL"; then skip "$C" CIBotNode "download failed ($NODE_FORK_URL)"; continue; fi
    sha=$(sha256sum "$d/pkg.tgz" | cut -d' ' -f1); echo "node-fork sha256 $sha"
    if [ -n "${NODE_FORK_SHA256:-}" ] && [ "$sha" != "$NODE_FORK_SHA256" ]; then skip "$C" CIBotNode "sha256 $sha does not match the pin"; continue; fi
    ( cd "$d" && npm init -y >/dev/null 2>&1 && npm install --ignore-scripts --no-audit --no-fund ./pkg.tgz > install.log 2>&1 ) || { skip "$C" CIBotNode "npm install failed (see artifact)"; tail -5 "$d/install.log"; continue; }
    cat > "$d/join.js" <<JS
$JOIN_JS_BODY
const mc = require('minecraft-protocol');
const c = mc.createClient({ host, port: +port, username: name, auth: 'offline', version: ver });
c.once('login', () => { console.log('PROBE login'); setTimeout(() => { c.end('probe done'); }, 8000); });
c.on('disconnect', p => console.log('PROBE disconnect ' + JSON.stringify(p).slice(0, 200)));
c.on('error', e => console.log('PROBE error ' + e.message));
c.on('end', r => done('end ' + r));
JS
    attempt "$C" "$C (sha256 ${sha:0:12}, $NODE_FORK_VERSION)" CIBotNode node "$d/join.js" CIBotNode 127.0.0.1 "$PORT" "$NODE_FORK_VERSION" ;;
  mineflayer)  # data for 26.1 only (protocol 775): a 26.2+ server needs ViaBackwards
    ( cd "$d" && npm init -y >/dev/null 2>&1 && npm install --ignore-scripts --no-audit --no-fund mineflayer@4.39.0 > install.log 2>&1 ) || { skip "$C" CIBotMf "npm install failed (see artifact)"; tail -5 "$d/install.log"; continue; }
    cat > "$d/join.js" <<JS
$JOIN_JS_BODY
const mineflayer = require('mineflayer');
const bot = mineflayer.createBot({ host, port: +port, username: name, auth: 'offline', version: ver });
bot.once('spawn', () => { console.log('PROBE spawn'); setTimeout(() => bot.quit('probe done'), 8000); });
bot.on('kicked', r => console.log('PROBE kicked ' + JSON.stringify(r).slice(0, 200)));
bot.on('error', e => console.log('PROBE error ' + e.message));
bot.on('end', r => done('end ' + r));
JS
    attempt "$C" "$C (4.39.0, $MINEFLAYER_VERSION)" CIBotMf node "$d/join.js" CIBotMf 127.0.0.1 "$PORT" "$MINEFLAYER_VERSION" ;;
  mcc|mcc2-help)
    if [ "$C" = mcc ]; then api="https://api.github.com/repos/MCCTeam/Minecraft-Console-Client/releases/latest"
    else api="https://api.github.com/repos/MCCTeam/Minecraft-Console-Client/releases/tags/v2.0.0-early-access.12"; fi
    curl -fsSL -A "$UA" ${GH_TOKEN:+-H "Authorization: Bearer $GH_TOKEN"} "$api" > "$d/release.json" 2>/dev/null
    ASSET=$(python3 -c '
import sys, json
try: r = json.load(open(sys.argv[1]))
except Exception: r = {}
a = [x for x in r.get("assets", []) if "linux" in x["name"].lower() and "x64" in x["name"].lower() and "musl" not in x["name"].lower() and not x["name"].lower().endswith((".sha256", ".txt"))]
print((a[0]["browser_download_url"] + "\t" + r.get("tag_name", "?")) if a else "")' "$d/release.json")
    if [ -z "$ASSET" ]; then skip "$C" CIBotMcc "no linux-x64 asset found in $api"; python3 -c 'import json,sys; print([x["name"] for x in json.load(open(sys.argv[1])).get("assets", [])])' "$d/release.json" 2>/dev/null; continue; fi
    url="${ASSET%%$'\t'*}"; tag="${ASSET##*$'\t'}"; curl -fsSL -A "$UA" -o "$d/mcc.bin" "$url" || { skip "$C" CIBotMcc "download failed"; continue; }
    if unzip -tq "$d/mcc.bin" >/dev/null 2>&1; then ( cd "$d" && unzip -qo mcc.bin -d x ); elif tar -tzf "$d/mcc.bin" >/dev/null 2>&1; then mkdir -p "$d/x" && tar -xzf "$d/mcc.bin" -C "$d/x"; else mkdir -p "$d/x" && cp "$d/mcc.bin" "$d/x/MinecraftClient"; fi
    BIN=$(find "$d/x" -type f \( -name 'MinecraftClient' -o -name 'Mcc.Cli' \) | head -1); [ -n "$BIN" ] || BIN=$(find "$d/x" -type f ! -name '*.ini' ! -name '*.pdb' ! -name '*.json' | head -1)
    [ -n "$BIN" ] || { skip "$C" CIBotMcc "no executable in the download"; continue; }
    chmod +x "$BIN"; export DOTNET_SYSTEM_GLOBALIZATION_INVARIANT=1
    if [ "$C" = mcc2-help ]; then   # flags of the 2.0 CLI are not known yet: capture --help for the next agent, do not guess a join command
      ( cd "$d" && timeout 30 "$BIN" --help > help.txt 2>&1 ); head -80 "$d/help.txt"
      note "| $C ($tag) | - | not attempted | help captured only (artifact: clients/$C/help.txt); a join needs the right flags |"; continue
    fi
    # MCC 1.x: <login> <password|-> <server>:<port>, "-" = offline login. stdin stays open, /quit after the hold time
    attempt "$C" "$C ($tag)" CIBotMcc bash -c "(sleep $((SECS - 15)); echo '/quit') | '$BIN' CIBotMcc - 127.0.0.1:$PORT" ;;
  *) skip "$C" "-" "unknown client id" ;;
  esac
done

echo "stop" >&3; t=0; while kill -0 "$SPID" 2>/dev/null; do [ "$t" -ge 90 ] && { kill -9 "$SPID"; break; }; sleep 2; t=$((t + 2)); done; exec 3>&-
note ""; note "Server log lines about Via: $(grep -cE 'ViaVersion|ViaBackwards' "$RUN/server/server.log")"
[ -n "${GITHUB_STEP_SUMMARY:-}" ] && cat "$SUMMARY" >> "$GITHUB_STEP_SUMMARY"
cat "$SUMMARY"; exit 0

#!/bin/bash
cd -- "$(dirname -- "$0")" || exit 1
node_executable="$(command -v node 2>/dev/null || true)"
if [[ -z "$node_executable" ]]; then
  for candidate in "$HOME/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/bin/node" "/Applications/ChatGPT.app/Contents/Resources/cua_node/bin/node"; do
    if [[ -x "$candidate" ]]; then node_executable="$candidate"; break; fi
  done
fi
if [[ -z "$node_executable" ]] || ! "$node_executable" -e 'process.exit(Number(process.versions.node.split(".")[0]) >= 22 ? 0 : 1)'; then
  echo "Install Node.js 22 or newer from https://nodejs.org, then reopen this launcher."
  read -r -p "Press Return to close."
  exit 1
fi
open "http://localhost:4173" >/dev/null 2>&1 &
"$node_executable" scripts/serve.mjs
read -r -p "Press Return to close."

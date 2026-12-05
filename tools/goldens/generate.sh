#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
# Generates reference SVG and PNG for every corpus diagram with the pinned mermaid-cli.
# Runs in the "Goldens" workflow; locally it needs `npm ci` in tools/goldens first.
set -euo pipefail

root=$(cd "$(dirname "$0")/../.." && pwd)
mmdc="$root/tools/goldens/node_modules/.bin/mmdc"
config="$root/tools/goldens/puppeteer-config.json"
out="$root/goldens"

rm -rf "$out"
mkdir -p "$out"

total=0
failed=0
while IFS= read -r -d '' src; do
  rel=${src#"$root/corpus/"}
  base="$out/${rel%.mmd}"
  mkdir -p "$(dirname "$base")"
  total=$((total + 1))
  if "$mmdc" --quiet --puppeteerConfigFile "$config" --input "$src" --output "$base.svg" &&
     "$mmdc" --quiet --puppeteerConfigFile "$config" --input "$src" --output "$base.png" --scale 1; then
    :
  else
    echo "::warning::mermaid-cli failed for $rel"
    echo "$rel" >> "$out/FAILED.txt"
    rm -f "$base.svg" "$base.png"
    failed=$((failed + 1))
  fi
done < <(find "$root/corpus" -name '*.mmd' -print0 | sort -z)

node - "$root" "$total" "$failed" > "$out/meta.json" <<'JS'
const [root, total, failed] = process.argv.slice(2);
const lock = require(`${root}/tools/goldens/package-lock.json`).packages;
const v = (name) => lock[`node_modules/${name}`].version;
console.log(JSON.stringify({
  generator: "tools/goldens/generate.sh",
  mermaidCli: v("@mermaid-js/mermaid-cli"),
  mermaid: v("mermaid"),
  puppeteer: v("puppeteer"),
  node: process.version,
  runnerImage: `${process.env.ImageOS ?? "local"} ${process.env.ImageVersion ?? ""}`.trim(),
  diagrams: Number(total),
  failed: Number(failed),
}, null, 2));
JS

echo "Generated goldens for $((total - failed)) of $total diagrams."

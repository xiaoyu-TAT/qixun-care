#!/usr/bin/env bash
# 与 IDEA 编码规约扫描共用阿里 P3C 规则，报告和工具均留在本地。
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p .local/tools target
name=p3c-pmd-2.1.1-jar-with-dependencies.jar
jar=.local/tools/$name
digest=c7592e07478adbd411d3afbc82e8a1a9ab56e0c4434ad85eaccb72aecd4fb519
verify() {
  if command -v sha256sum >/dev/null; then
    printf '%s  %s\n' "$digest" "$1" | sha256sum -c -
  else
    printf '%s  %s\n' "$digest" "$1" | shasum -a 256 -c -
  fi
}
if [[ ! -f $jar ]]; then
  temp=$(mktemp .local/tools/p3c.XXXXXXXX)
  trap 'rm -f "$temp"' EXIT
  curl -fsSL --retry 2 --max-time 120 "https://repo.maven.apache.org/maven2/com/alibaba/p3c/p3c-pmd/2.1.1/$name" -o "$temp"
  verify "$temp"
  mv "$temp" "$jar"
else
  verify "$jar"
fi
sources=(zzyl-*/src/main/java)
rules=(rulesets/java/ali-{comment,concurrent,constant,exception,flowcontrol,naming,oop,orm,other,set}.xml)
report=target/p3c.xml
IFS=,
java -cp "$jar" net.sourceforge.pmd.PMD -d "${sources[*]}" -R "${rules[*]}" \
  -language java -version 11 -encoding UTF-8 -no-cache -failOnViolation false -f xml -r "$report"
if grep -Eq '<(error|configerror)[ >]' "$report"; then
  echo "扫描未完整执行，请检查 $report" >&2
  exit 1
fi
echo "编码规约报告 ${report}，待复核项 $(grep -c '<violation ' "$report" || true)"

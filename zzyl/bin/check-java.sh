#!/usr/bin/env bash
# 本地、GitHub Actions 和 Jenkins 使用同一套 P3C 规则。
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
status=0
rm -f "$report"
java -cp "$jar" net.sourceforge.pmd.PMD -d "${sources[*]}" -R "${rules[*]}" \
  -language java -version 11 -encoding UTF-8 -no-cache -failOnViolation true -f xml -r "$report" || status=$?

# PMD 6 在部分文件解析失败时仍会输出报告，必须同时核对退出码和报告内容。
python3 - "$report" "$status" <<'PY'
import sys
from pathlib import Path
from xml.etree import ElementTree

report, status = sys.argv[1:]
try:
    root = ElementTree.parse(report).getroot()
except (OSError, ElementTree.ParseError):
    sys.exit(f"扫描未完整执行，请检查 {report}")

namespace = "{http://pmd.sourceforge.net/report/2.0.0}"
if (root.tag != namespace + "pmd" or status not in ("0", "4")
        or root.find(namespace + "error") is not None
        or root.find(namespace + "configerror") is not None):
    sys.exit(f"扫描未完整执行，请检查 {report}")

count = 0
for source in root.findall(namespace + "file"):
    path = Path(source.attrib["name"]).resolve().relative_to(Path.cwd())
    for issue in source.findall(namespace + "violation"):
        count += 1
        print(f'{path}:{issue.attrib["beginline"]} {issue.attrib["rule"]}')
print(f"Java 编码规约共 {count} 条违规，报告见 {report}")
if count or status != "0":
    sys.exit("请修复规约问题后重新运行 ./bin/check-java.sh")
PY

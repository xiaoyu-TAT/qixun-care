#!/usr/bin/env bash
# 使用已下载的同一工具验证门禁，临时样例不会进入项目源码或覆盖实际报告。
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/bin" "$work/.local/tools" "$work/zzyl-sample/src/main/java"
cp bin/check-java.sh "$work/bin/"
cp .local/tools/p3c-pmd-*.jar "$work/.local/tools/"
cd "$work"
source_file=zzyl-sample/src/main/java/Example.java
cat > "$source_file" <<'JAVA'
/**
 * 门禁样例。
 *
 * @author zzyl
 */
public class Example
{
    public int sign(boolean positive)
    {
        if (positive)
        {
            return 1;
        }
        return 0;
    }
}
JAVA
./bin/check-java.sh > clean.log 2>&1 || { cat clean.log; exit 1; }
sed '/^        [}{]$/d' "$source_file" > violation.java
mv violation.java "$source_file"
if ./bin/check-java.sh > violation.log 2>&1; then
    echo '缺少大括号时门禁仍然放行。' >&2
    exit 1
fi
grep -q 'NeedBraceRule' violation.log || { cat violation.log; exit 1; }
echo 'public class Example {' > "$source_file"
if ./bin/check-java.sh > syntax.log 2>&1; then
    echo '源码解析失败时门禁仍然放行。' >&2
    exit 1
fi
grep -q '扫描未完整执行' syntax.log || { cat syntax.log; exit 1; }
echo 'Java 规约门禁验证通过。'

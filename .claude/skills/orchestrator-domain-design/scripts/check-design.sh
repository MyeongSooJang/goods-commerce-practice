#!/usr/bin/env bash
# 변경·추가된 Java 파일에서 중첩 타입과 행동 없는 record를 찾는다. 사용: check-design.sh [비교할 커밋, 기본 HEAD]
cd "$(git rev-parse --show-toplevel)" || exit 1
base="${1:-HEAD}"

files=$( { git diff --name-only "$base" -- '*.java'; git ls-files --others --exclude-standard -- '*.java'; } | sort -u | grep -v '/src/test/')
if [ -z "$files" ]; then
  echo "검사할 변경된 Java 파일이 없습니다."
  exit 0
fi

nested=0
shell=0

for file in $files; do
  [ -f "$file" ] || continue

  hits=$(grep -nE '^[[:space:]]+((public|private|protected|static|final|abstract|sealed)[[:space:]]+)*(class|record|enum|interface)[[:space:]]+[A-Za-z_]' "$file" \
         | grep -vE '^[0-9]+:[[:space:]]*(//|\*)')
  if [ -n "$hits" ]; then
    nested=1
    echo "[중첩 타입] $file"
    echo "$hits" | sed 's/^/    /'
  fi

  if grep -qE '^public record ' "$file"; then
    body=$(awk '/^public record /{f=1} f' "$file" | tr -d '\r')
    if ! echo "$body" | grep -qE '^[[:space:]]+(public|private|static)[^=;]*\(.*\)[[:space:]]*(\{|throws)' \
       && ! echo "$body" | grep -qE '^[[:space:]]+[A-Za-z]+\(.*\)[[:space:]]*\{'; then
      shell=1
      echo "[행동 없는 record] $file"
    fi
  fi
done

if [ $nested -eq 0 ] && [ $shell -eq 0 ]; then
  echo "점검 통과: 중첩 타입과 행동 없는 record가 없습니다."
else
  echo
  echo "위 항목이 이번에 새로 만든 것이면 고치고, 기존 코드면 보고에 범위 밖으로 적으세요."
fi
exit 0

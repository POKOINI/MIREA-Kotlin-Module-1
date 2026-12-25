#!/usr/bin/env bash
# Дополнительная проверка чистого Kotlin/JVM без Android SDK.
# Не скачивает зависимости и не подменяет Gradle/Android сборку.
set -euo pipefail

if [[ $# != 1 || ! -d "$1" ]]; then
  echo "Usage: $0 DIRECTORY_WITH_VERIFIED_JARS" >&2
  exit 2
fi
root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
jars="$(cd -- "$1" && pwd)"
(cd -- "$jars" && sha256sum -c "$root/scripts/domain-jvm-tools.sha256")
out="$(mktemp -d)"
trap 'rm -rf -- "$out"' EXIT
compiler_cp=""
while read -r hash file; do
  compiler_cp="${compiler_cp:+$compiler_cp:}$jars/$file"
done < "$root/scripts/domain-jvm-tools.sha256"
test_cp="$jars/kotlin-stdlib-2.2.10.jar:$jars/junit-4.13.2.jar:$jars/hamcrest-core-1.3.jar:$jars/annotations-13.0.jar"
main="$root/app/src/main/kotlin/ru/mirea/kotlin/module1"
test="$root/app/src/test/kotlin/ru/mirea/kotlin/module1"
java -Djava.io.tmpdir="$out" -cp "$compiler_cp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -no-stdlib -no-reflect -jvm-target 17 -classpath "$test_cp" -d "$out/domain.jar" \
  "$main/StudyPlan.kt" "$main/PlanPersistence.kt" "$test/StudyPlanTest.kt" "$test/PlanPersistenceTest.kt"
java -cp "$out/domain.jar:$test_cp" org.junit.runner.JUnitCore \
  ru.mirea.kotlin.module1.StudyPlanTest ru.mirea.kotlin.module1.PlanPersistenceTest

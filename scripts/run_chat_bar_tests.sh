#!/usr/bin/env bash
cd "$(dirname "$0")/.." || exit 1
K=${KOTLIN_LIB:-/root/work/kotlinlib}
P=app/src/main/java/com/aeonlab/toolkit/hooks/items/messagebubble
tmp=$(mktemp -d) || exit 1
trap 'rm -rf "$tmp"' EXIT
java -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect \
  -cp "$K/kotlin-stdlib-2.4.0.jar" "$P"/ChatBar{Runtime,Targets,Surface}.kt \
  "$P"/../conversationtabs/{TabGlassSurface,HomeRowPolicy,HomeRowBinding,HomeRowHighlight}.kt scripts/tests/glass/bars/*.kt -d "$tmp/tests.jar" &&
java -cp "$tmp/tests.jar:$K/*" com.aeonlab.toolkit.hooks.items.messagebubble.ChatBarRegressionKt &&
java -cp "$tmp/tests.jar:$K/*" com.aeonlab.toolkit.hooks.items.conversationtabs.TabGlassRegressionKt &&
java -cp "$tmp/tests.jar:$K/*" com.aeonlab.toolkit.hooks.items.conversationtabs.HomeRowRegressionKt

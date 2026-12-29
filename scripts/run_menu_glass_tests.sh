#!/usr/bin/env bash
cd "$(dirname "$0")/.." || exit 1
K=${KOTLIN_LIB:-/root/work/kotlinlib}
P=app/src/main/java/com/aeonlab/toolkit/hooks/items/chatmenulayout
tmp=$(mktemp -d) || exit 1
trap 'rm -rf "$tmp"' EXIT
java -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -cp "$K/kotlin-stdlib-2.4.0.jar" "$P"/{MenuGlass,HomeMenu}Policy.kt scripts/tests/glass/{MenuGlass,HomeMenu}Regression.kt "$P/MenuGlass.kt" scripts/tests/glass/MenuSurfaceRegression.kt scripts/tests/glass/bars/{Graphics,Views,Drawable,Widgets,Configuration,GlassStub,Preferences}.kt -d "$tmp/tests.jar" &&
java -cp "$tmp/tests.jar:$K/*" com.aeonlab.toolkit.hooks.items.chatmenulayout.MenuGlassRegressionKt &&
java -cp "$tmp/tests.jar:$K/*" com.aeonlab.toolkit.hooks.items.chatmenulayout.HomeMenuRegressionKt &&
java -cp "$tmp/tests.jar:$K/*" com.aeonlab.toolkit.hooks.items.chatmenulayout.MenuSurfaceRegressionKt

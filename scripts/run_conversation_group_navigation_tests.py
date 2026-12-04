#!/usr/bin/env python3
"""Compile the production navigation policy and exercise delayed callback ordering without Gradle."""
from pathlib import Path
import os
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
CACHE = Path.home() / ".gradle/caches/modules-2/files-2.1"
SOURCE = ROOT / "app/src/main/java/com/aeonlab/toolkit/hooks/items/conversationgroup/ConversationGroupNavigationState.kt"


def jar(group, name, version):
    matches = list((CACHE / group / name / version).glob(f"*/{name}-{version}.jar"))
    if not matches:
        raise RuntimeError(f"Missing cached compiler dependency: {group}:{name}:{version}")
    return str(matches[0])


stdlib = jar("org.jetbrains.kotlin", "kotlin-stdlib", "2.4.0")
compiler = [
    jar("org.jetbrains.kotlin", "kotlin-compiler-embeddable", "2.4.0"),
    stdlib,
    jar("org.jetbrains.kotlin", "kotlin-reflect", "2.3.20"),
    jar("org.jetbrains.kotlin", "kotlin-script-runtime", "2.4.0"),
    jar("org.jetbrains.kotlinx", "kotlinx-coroutines-core-jvm", "1.8.0"),
    jar("org.jetbrains", "annotations", "13.0"),
]
JAVA = os.environ.get("JAVA", "java")
TEST = r"""
package com.aeonlab.toolkit.hooks.items.conversationgroup

fun main() {
    var cases = 0
    fun scenario(name: String, run: () -> Unit) {
        run()
        cases++
        println("PASS $name")
    }
    scenario("real chat cancels both queued sweep and resume cleanup") {
        val state = ConversationGroupNavigationState()
        val token = state.beginExit()
        var closes = 0
        val sweep = { if (state.isCurrentExit(token)) closes++ }
        val resume = { if (state.isCurrentExit(token)) closes++ }
        state.cancelExit()
        sweep()
        resume()
        check(closes == 0)
    }
    scenario("old expiry cannot stop a later group exit") {
        val state = ConversationGroupNavigationState()
        val first = state.beginExit()
        state.cancelExit()
        val second = state.beginExit()
        state.finishExit(first)
        check(state.isCurrentExit(second))
        check(!state.isCurrentExit(first))
    }
    scenario("overlapping exits invalidate earlier callbacks") {
        val state = ConversationGroupNavigationState()
        val first = state.beginExit()
        val second = state.beginExit()
        check(!state.isCurrentExit(first))
        check(state.isCurrentExit(second))
    }
    scenario("completed exit rejects duplicate queued cleanup") {
        val state = ConversationGroupNavigationState()
        val token = state.beginExit()
        state.finishExit(token)
        check(!state.pendingExit)
        check(!state.isCurrentExit(token))
    }
    scenario("quick group reentry leaves no cleanup eligible") {
        val state = ConversationGroupNavigationState()
        val queued = (1..100).map { state.beginExit() }
        state.cancelExit()
        check(queued.none(state::isCurrentExit))
    }
    scenario("late callbacks from repeated navigation cannot close current chat") {
        val state = ConversationGroupNavigationState()
        val queued = mutableListOf<Long>()
        repeat(1000) {
            queued.add(state.beginExit())
            state.cancelExit()
        }
        val current = state.beginExit()
        for (old in queued.reversed()) {
            check(!state.isCurrentExit(old))
            state.finishExit(old)
            check(state.isCurrentExit(current))
        }
        state.cancelExit()
        check(!state.isCurrentExit(current))
    }
    println("$cases navigation scenarios passed")
}
"""

with tempfile.TemporaryDirectory(prefix="hchat-group-navigation-") as directory:
    work = Path(directory)
    test = work / "NavigationTest.kt"
    test.write_text(TEST)

    def verify(source, name):
        artifact = work / f"{name}.jar"
        compile_result = subprocess.run(
            [JAVA, "-Xmx384m", "-cp", os.pathsep.join(compiler),
             "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
             "-no-stdlib", "-no-reflect", "-classpath", stdlib,
             str(source), str(test), "-d", str(artifact)],
            capture_output=True, text=True, timeout=60,
        )
        if compile_result.returncode:
            raise RuntimeError(compile_result.stdout + compile_result.stderr)
        return subprocess.run(
            [JAVA, "-cp", os.pathsep.join([str(artifact), stdlib]),
             "com.aeonlab.toolkit.hooks.items.conversationgroup.NavigationTestKt"],
            capture_output=True, text=True, timeout=20,
        )

    result = verify(SOURCE, "production")
    print(result.stdout, end="")
    if result.returncode:
        raise RuntimeError(result.stderr)
    # Fault injection must make the same scenarios reject stale callbacks.
    original = SOURCE.read_text()
    needle = "pendingExit && generation == token"
    assert original.count(needle) == 1
    mutant = work / "BrokenNavigationState.kt"
    mutant.write_text(original.replace(needle, "pendingExit"))
    result = verify(mutant, "fault-injection")
    if result.returncode == 0:
        raise RuntimeError("Regression suite accepted stale callbacks after fault injection")
    print("PASS fault injection: stale callback protection failure detected")

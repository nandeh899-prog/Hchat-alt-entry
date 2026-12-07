#!/usr/bin/env python3
"""Record/verify the pre-refactor regression baseline for keyword-reply native work."""
from __future__ import annotations

import hashlib
import json
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BASELINE = ROOT / "scripts/tests/keyword_reply/baseline.json"

PROTECTED = [
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/theme/ThemeFeature.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/theme/ThemeSettings.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/theme/ThemeSpec.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/theme/ThemeSync.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/theme/ThemeLibrary.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/theme/ThemeImageStore.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/theme/ThemeFileIo.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/conversationgroup/ConversationGroupNavigationState.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/conversationgroup/ConversationGroupRuntime.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/conversationtabs/ConversationTabsRuntime.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/floatingshortcut/FloatingShortcutIconLoader.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/scheduledtask/ScheduledTaskFeature.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/scheduledtask/ScheduledTaskSettings.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/scheduledtask/ScheduledNetworkContent.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/autoreply/AutoReplyRuntime.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/autoreply/AutoReplySettings.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/musicorder/QQMusicClient.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/musicorder/QQMusicOrderRuntime.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/musicorder/QQMusicOrderSettings.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply/KeywordReplyFeature.kt",
    "app/src/main/java/com/aeonlab/toolkit/ui/miuix/MiuixSettingsPage.kt",
]

SUITES = [
    "node scripts/run_keyword_reply_tests.cjs",
    "node scripts/run_scheduled_task_tests.cjs",
    "node scripts/run_conversation_tabs_tests.cjs",
    "node scripts/run_conversation_tabs_lifecycle_tests.cjs",
    "node scripts/run_conversation_group_home_tests.cjs",
    "node scripts/run_conversation_group_parent_runtime_tests.cjs",
    "node scripts/run_floating_icon_tests.cjs /root/work/kotlinlib",
    "node scripts/run_message_block_tests.cjs",
    "node scripts/run_voice_compat_tests.cjs",
    "python3 scripts/run_conversation_group_navigation_tests.py",
    "python3 scripts/run_keyword_reply_native_tests.py",
    "python3 scripts/run_keyword_reply_ai_tests.py",
    "python3 scripts/run_keyword_reply_music_tests.py",
]

# Suites resolve ~/.gradle and the Kotlin compiler cache, so HOME must be set.
SUITE_ENV = {"PATH": "/usr/bin:/bin", "HOME": "/root", "TMPDIR": "/tmp"}


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def git(*args: str) -> str:
    return subprocess.run(
        ["git", "-c", "safe.directory=*", *args],
        cwd=ROOT, capture_output=True, text=True, check=True,
        env={"PATH": "/usr/bin:/bin", "GIT_PAGER": "cat", "HOME": "/root"},
    ).stdout.strip()


def snapshot() -> dict:
    files = {}
    for relative in PROTECTED:
        path = ROOT / relative
        files[relative] = sha256(path) if path.is_file() else None
    return {
        "commit": git("rev-parse", "HEAD"),
        "branch": git("rev-parse", "--abbrev-ref", "HEAD"),
        "files": files,
        "suites": SUITES,
        "apk": {
            "path": "/sdcard/Download/Toolbox-coexist-test-1109.apk",
            "versionCode": "1109",
            "sha256": "3199bef8a3aff2d484de5c909332b5d27027cdaf36ddbf1baefb58af56551a98",
        },
    }


def record() -> int:
    data = snapshot()
    BASELINE.parent.mkdir(parents=True, exist_ok=True)
    BASELINE.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n")
    print(f"baseline written: {BASELINE.relative_to(ROOT)}")
    print(f"commit={data['commit']} branch={data['branch']} files={len(data['files'])}")
    return 0


# 原始指纹永不自动重录。原生化只允许下列有意重构，仍逐项报告。
NATIVE_ALLOWED = {
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply/KeywordReplyFeature.kt",
    "app/src/main/java/com/aeonlab/toolkit/ui/miuix/MiuixSettingsPage.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/autoreply/AutoReplyRuntime.kt",
    "app/src/main/java/com/aeonlab/toolkit/hooks/items/musicorder/QQMusicOrderRuntime.kt",
}


def verify(native: bool = False) -> int:
    if not BASELINE.is_file():
        print("baseline missing; run record first", file=sys.stderr)
        return 2
    expected = json.loads(BASELINE.read_text())
    current = snapshot()
    problems = []
    if current["commit"] != expected["commit"]:
        print(f"note: HEAD moved {expected['commit'][:8]} -> {current['commit'][:8]}")
    for relative, digest in expected["files"].items():
        if current["files"].get(relative) != digest:
            if native and relative in NATIVE_ALLOWED:
                print(f"expected native refactor (review required): {relative}")
            else:
                problems.append(f"changed: {relative}")
    if problems:
        print("protected files changed:", file=sys.stderr)
        for item in problems:
            print(f"  {item}", file=sys.stderr)
        return 1
    if native:
        print("native boundary intact: all protected files outside explicit refactor scope unchanged")
    else:
        print(f"baseline intact: {len(expected['files'])} protected files unchanged")
    return 0


def run_suites() -> int:
    """Run every suite with the environment the scripts expect."""
    failures = []
    for command in SUITES:
        result = subprocess.run(
            command, shell=True, cwd=ROOT, capture_output=True, text=True,
            env=SUITE_ENV, timeout=600,
        )
        tail = (result.stdout + result.stderr).strip().splitlines()[-1:] or [""]
        print(f"{'PASS' if result.returncode == 0 else 'FAIL'} {command} :: {tail[0][:120]}", flush=True)
        if result.returncode != 0:
            failures.append(command)
    if failures:
        print(f"{len(failures)} suite(s) failed", file=sys.stderr)
        return 1
    print(f"all {len(SUITES)} suites passed")
    return 0


if __name__ == "__main__":
    action = sys.argv[1] if len(sys.argv) > 1 else "verify"
    if action == "record":
        raise SystemExit(record())
    if action == "suites":
        raise SystemExit(run_suites())
    raise SystemExit(verify(native=action == "verify-native"))
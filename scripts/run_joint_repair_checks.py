"""Joint repair checks; not an Android build or device acceptance test."""
import os
import pathlib
import runpy
import tempfile

ROOT = pathlib.Path(__file__).resolve().parents[1]

def main():
    # Older local library folders can contain inaccessible links to Termux.
    # Use the same readable Gradle cache as the existing focused checks.
    libraries = tempfile.TemporaryDirectory(prefix="details-check-libs-")
    if not os.environ.get("KOTLIN_LIB_DIR"):
        cache = pathlib.Path.home() / ".gradle/caches/modules-2/files-2.1"
        dependencies = [
            ("org.jetbrains.kotlin", "kotlin-compiler-embeddable", "2.4.0"),
            ("org.jetbrains.kotlin", "kotlin-stdlib", "2.4.0"),
            ("org.jetbrains.kotlin", "kotlin-reflect", "2.3.20"),
            ("org.jetbrains.kotlin", "kotlin-script-runtime", "2.4.0"),
            ("org.jetbrains.kotlinx", "kotlinx-coroutines-core-jvm", "1.8.0"),
            ("org.jetbrains", "annotations", "13.0"),
        ]
        for group, name, version in dependencies:
            matches = list((cache / group / name / version).glob("*/" + name + "-" + version + ".jar"))
            assert len(matches) == 1 and matches[0].is_file(), (name, matches)
            (pathlib.Path(libraries.name) / matches[0].name).symlink_to(matches[0])
        os.environ["KOTLIN_LIB_DIR"] = libraries.name
    legacy = runpy.run_path(str(ROOT / "scripts/run_1192_repair_checks.py"))
    runner = legacy["main"]
    state = runner.__globals__
    log = pathlib.Path("/sdcard/Download/工具箱/glass-port-repair/unified-joint-tests.log")
    state["LOG"] = log
    state["JOBS"] = state["JOBS"] + [
        ["node", "scripts/" + name] for name in [
            "run_secretfriend_sql_scope_tests.cjs",
            "run_secretfriend_private_integration.cjs",
            "run_secretfriend_contacts_refresh_tests.cjs",
            "run_secretfriend_channels_tests.cjs",
            "run_secretfriend_gesture_delivery_tests.cjs",
            "run_global_menu_anchor_tests.cjs",
            "run_conversation_tabs_filter_restore_tests.cjs",
            "run_global_menu_lifecycle_tests.cjs",
            "run_theme_settle_chat_tests.cjs",
            "run_message_details_params_tests.cjs",
            "run_message_details_layout_tests.cjs",
            "run_message_details_predraw_tests.cjs",
            "run_message_details_rebind_tests.cjs",
            "run_message_details_avatar_spacing_tests.cjs",
            "run_message_details_avatar_position_tests.cjs",
            "run_message_details_avatar_schedule_tests.cjs",
            "run_message_details_avatar_frame_tests.cjs",
            "run_message_details_avatar_observer_tests.cjs",
            "run_global_menu_chat_anchor_tests.cjs",
            "run_global_menu_group_tests.cjs",
            "run_message_account_scope_tests.cjs",

        ]
    ]
    return runner()


def run_with_status(runner, status):
    """Invalidate old success before starting; publish completion atomically."""
    status.parent.mkdir(parents=True, exist_ok=True)

    def publish(value):
        pending = status.with_name(status.name + ".tmp")
        pending.write_text(value)
        os.replace(pending, status)

    publish("RUNNING")
    try:
        code = runner()
    except BaseException:
        publish("ABORTED")
        raise
    publish(str(code))
    return code


if __name__ == "__main__":
    status = pathlib.Path("/sdcard/Download/工具箱/glass-port-repair/unified-joint-tests.status")
    raise SystemExit(run_with_status(main, status))

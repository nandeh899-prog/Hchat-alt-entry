"""1196 focused checks; not an Android build or device acceptance test."""
import pathlib
import runpy

ROOT = pathlib.Path(__file__).resolve().parents[1]


def main():
    scope = runpy.run_path(str(ROOT / "scripts/run_1192_repair_checks.py"))
    runner = scope["main"]
    state = runner.__globals__
    log = pathlib.Path("/sdcard/Download/工具箱/glass-port-repair/unified1196-tests.log")
    state["LOG"] = log
    state["JOBS"] = state["JOBS"] + [
        ["node", "scripts/" + name] for name in [
            "run_secretfriend_sql_scope_tests.cjs",
            "run_secretfriend_private_integration.cjs",
            "run_secretfriend_contacts_refresh_tests.cjs",
            "run_secretfriend_gesture_delivery_tests.cjs",
        ]
    ]
    code = runner()
    log.with_suffix(".status").write_text(str(code))
    return code


if __name__ == "__main__":
    raise SystemExit(main())

"""Run focused repair checks; not an Android build or device acceptance test."""
import pathlib
import subprocess

ROOT = pathlib.Path(__file__).resolve().parents[1]
LOG = pathlib.Path("/sdcard/Download/工具箱/glass-port-repair/unified1192-tests.log")
JOBS = [
    ["node", "scripts/run_home_startup_attachment_tests.cjs"],
    ["node", "scripts/run_home_row_stability_tests.cjs"],
    ["node", "scripts/run_secretfriend_title_anchor_tests.cjs"],
    ["node", "scripts/run_theme_surface_boundary_tests.cjs"],
    ["node", "scripts/run_backdrop_sample_tests.cjs"],
    ["node", "scripts/run_backdrop_readiness_tests.cjs"],
    ["node", "scripts/run_backdrop_probe_retry_tests.cjs"],
    ["node", "scripts/run_backdrop_draw_retry_tests.cjs"],
    ["node", "scripts/run_backdrop_lifecycle_tests.cjs"],

    ["node", "scripts/run_conversation_group_home_tests.cjs"],
    ["node", "scripts/run_conversation_tabs_tests.cjs"],
    ["python3", "scripts/run_conversation_tabs_sql_tests.py"],
    ["node", "scripts/run_conversation_tabs_footer_count_tests.cjs"],
    ["node", "scripts/run_conversation_tabs_host_lifecycle_tests.cjs"],
    ["python3", "scripts/run_conversation_group_navigation_tests.py"],
    ["node", "scripts/run_global_menu_sidebar_tests.cjs"],
    ["node", "scripts/run_tab_query_scope_tests.cjs"],
    ["node", "scripts/run_tab_diagnostic_tests.cjs"],
]

def main():
    results = []
    LOG.parent.mkdir(parents=True, exist_ok=True)
    with LOG.open("w", buffering=1) as output:
        for command in JOBS:
            output.write("\n=== " + " ".join(command) + " ===\n")
            try:
                code = subprocess.run(
                    command, cwd=ROOT, stdout=output,
                    stderr=subprocess.STDOUT, timeout=240,
                ).returncode
            except Exception as error:
                output.write(type(error).__name__ + ": " + str(error) + "\n")
                code = 125
            results.append(code)
            output.write("EXIT=" + str(code) + "\n")
        output.write("\nRESULTS\n")
        for command, code in zip(JOBS, results):
            output.write(str(code) + " " + " ".join(command) + "\n")
        passed = all(code == 0 for code in results)
        output.write("ALL_PASSED=" + str(passed) + "\n")
    return 0 if passed else 1

if __name__ == "__main__":
    raise SystemExit(main())

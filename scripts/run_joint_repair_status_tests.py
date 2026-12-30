"""Fast status lifecycle checks; no Kotlin compiler or Android build."""
import pathlib
import runpy
import tempfile

runner_path = pathlib.Path(__file__).with_name("run_joint_repair_checks.py")
run = runpy.run_path(str(runner_path))["run_with_status"]

with tempfile.TemporaryDirectory() as directory:
    status = pathlib.Path(directory) / "nested" / "result.status"
    for code in (0, 1, 125):
        status.parent.mkdir(parents=True, exist_ok=True)
        status.write_text("0")

        def completed():
            assert status.read_text() == "RUNNING"
            return code

        assert run(completed, status) == code
        assert status.read_text() == str(code)

    for error in (RuntimeError, KeyboardInterrupt):
        status.write_text("0")

        def aborted():
            assert status.read_text() == "RUNNING"
            raise error()

        try:
            run(aborted, status)
        except error:
            pass
        else:
            raise AssertionError("Runner exception was swallowed")
        assert status.read_text() == "ABORTED"

    assert not list(status.parent.glob("*.tmp"))

print("PASS: stale success invalidated; exit codes preserved; exceptions and interrupts marked ABORTED; atomic temporary cleanup")

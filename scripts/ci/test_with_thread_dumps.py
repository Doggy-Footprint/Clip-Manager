import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

TOOL = Path(__file__).with_name("with_thread_dumps.py")


class WithThreadDumpsTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        self.dumps = self.root / "dumps"
        self.fake("jps", "echo 11; echo 22")
        self.fake("jstack", 'echo "threads of $2"')

    def fake(self, name, body):
        program = self.root / "bin" / name
        program.parent.mkdir(exist_ok=True)
        program.write_text(f"#!/bin/sh\n{body}\n")
        program.chmod(0o755)

    def run_tool(self, first_after, command):
        return subprocess.run(
            [sys.executable, "-I", TOOL, first_after, "60", self.dumps, "/bin/sh", "-c", f"PATH=/usr/bin:/bin; {command}"],
            env={"PATH": str(self.root / "bin")},
            capture_output=True,
            text=True,
            timeout=30,
        )

    def test_a_command_that_ends_in_time_leaves_no_dump(self):
        result = self.run_tool("60", "echo done")
        self.assertEqual((0, "done\n"), (result.returncode, result.stdout))
        self.assertFalse(self.dumps.exists())

    def test_the_exit_code_of_the_command_is_kept(self):
        self.assertEqual(7, self.run_tool("60", "exit 7").returncode)

    def test_a_command_that_takes_too_long_gets_the_threads_of_every_jvm_written(self):
        wait_for_both = f'until [ "$(cat "{self.dumps}"/*-22.txt 2>/dev/null)" ]; do sleep 0.05; done'
        self.assertEqual(0, self.run_tool("0.1", wait_for_both).returncode)
        self.assertEqual(
            ["threads of 11\n", "threads of 22\n"],
            sorted(dump.read_text() for dump in self.dumps.iterdir()),
        )

    def test_a_jvm_that_cannot_be_read_does_not_end_the_command(self):
        (self.root / "bin" / "jstack").unlink()
        wait_for_both = f'until [ "$(cat "{self.dumps}"/*-22.txt 2>/dev/null)" ]; do sleep 0.05; done'
        self.assertEqual(3, self.run_tool("0.1", f"{wait_for_both}; exit 3").returncode)


if __name__ == "__main__":
    unittest.main()

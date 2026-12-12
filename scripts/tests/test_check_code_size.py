"""Regression cases for the file size and complexity suppression ratchet."""
import contextlib
import importlib.util
import io
import json
import subprocess
import tempfile
import unittest
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parents[1]
SPEC = importlib.util.spec_from_file_location("check_code_size", SCRIPTS / "check-code-size.py")
CHECK = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(CHECK)

MAIN = "app/src/main/java/demo"


def kotlin(lines: int, header: str = "") -> str:
    body = header.splitlines() + [f"val v{i} = {i}" for i in range(lines - len(header.splitlines()))]
    return "\n".join(body) + "\n"


class CodeSizeCheckTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        subprocess.run(["git", "init", "-q"], cwd=self.root, check=True)
        self.baseline = {
            "maxLines": 10,
            "oversizedFiles": {f"{MAIN}/Big.kt": 15},
            "suppressions": {
                "function": {rule: 0 for rule in CHECK.RULES} | {"LongMethod": 1},
                "file": {rule: 0 for rule in CHECK.RULES},
            },
        }
        self.write(f"{MAIN}/Big.kt", kotlin(15, '@Suppress("LongMethod")\nfun big() {}'))
        self.write(f"{MAIN}/Small.kt", kotlin(5))
        self.save_baseline()

    def tearDown(self):
        self.tmp.cleanup()

    def write(self, relative: str, text: str) -> None:
        path = self.root / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")

    def save_baseline(self) -> None:
        CHECK.write_baseline(self.root / CHECK.BASELINE.name, self.baseline)

    def run_check(self, *args: str) -> tuple[int, str]:
        output = io.StringIO()
        with contextlib.redirect_stdout(output), contextlib.redirect_stderr(output):
            code = CHECK.main([*args, "--root", str(self.root)])
        return code, output.getvalue()

    def test_passes_at_baseline(self):
        self.assertEqual(self.run_check()[0], 0)

    def test_new_file_over_limit_fails(self):
        self.write(f"{MAIN}/New.kt", kotlin(11))
        code, output = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn("New.kt: 11 lines exceeds the 10-line limit", output)

    def test_untracked_files_are_checked(self):
        self.write(f"{MAIN}/Untracked.kt", kotlin(12))
        self.assertEqual(self.run_check()[0], 1)

    def test_test_sources_are_ignored(self):
        self.write("app/src/test/java/demo/HugeTest.kt", kotlin(50))
        self.write("app/src/androidTest/java/demo/HugeUiTest.kt", kotlin(50, '@Suppress("LongMethod")'))
        self.assertEqual(self.run_check()[0], 0)

    def test_grandfathered_file_may_not_grow(self):
        self.write(f"{MAIN}/Big.kt", kotlin(16, '@Suppress("LongMethod")\nfun big() {}'))
        code, output = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn("grew to 16 lines", output)

    def test_grandfathered_file_may_shrink(self):
        self.write(f"{MAIN}/Big.kt", kotlin(12, '@Suppress("LongMethod")\nfun big() {}'))
        code, output = self.run_check()
        self.assertEqual(code, 0)
        self.assertIn("shrank from 15 to 12 lines", output)

    def test_new_function_suppression_fails(self):
        self.write(f"{MAIN}/Small.kt", kotlin(5, '@Suppress("CyclomaticComplexMethod", "detekt:LongMethod")'))
        code, output = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn('function-level @Suppress("CyclomaticComplexMethod"): 1 > baseline 0', output)
        self.assertIn('function-level @Suppress("LongMethod"): 2 > baseline 1', output)

    def test_multiline_file_suppression_counts_separately(self):
        self.write(f"{MAIN}/Small.kt", kotlin(5, '@file:Suppress(\n    "TooManyFunctions",\n    "MagicNumber",\n)'))
        code, output = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn('file-level @Suppress("TooManyFunctions"): 1 > baseline 0', output)
        self.assertNotIn("MagicNumber", output)

    def test_removed_suppression_requires_lowering_baseline(self):
        self.write(f"{MAIN}/Big.kt", kotlin(15))
        code, output = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn("lower the baseline", output)
        self.assertEqual(self.run_check("--update")[0], 0)
        self.assertEqual(self.run_check()[0], 0)

    def test_update_lowers_and_drops_entries(self):
        self.write(f"{MAIN}/Big.kt", kotlin(9, '@Suppress("LongMethod")\nfun big() {}'))
        self.assertEqual(self.run_check("--update")[0], 0)
        saved = json.loads((self.root / CHECK.BASELINE.name).read_text())
        self.assertEqual(saved["oversizedFiles"], {})
        self.write(f"{MAIN}/Big.kt", kotlin(11))
        self.assertEqual(self.run_check()[0], 1)

    def test_update_refuses_to_raise_the_baseline(self):
        self.write(f"{MAIN}/Big.kt", kotlin(20, '@Suppress("LongMethod")\nfun big() {}'))
        self.write(f"{MAIN}/New.kt", kotlin(11))
        code, output = self.run_check("--update")
        self.assertEqual(code, 1)
        self.assertIn("Big.kt: 20 lines", output)
        self.assertIn("New.kt: 11 lines", output)
        saved = json.loads((self.root / CHECK.BASELINE.name).read_text())
        self.assertEqual(saved, self.baseline)


if __name__ == "__main__":
    unittest.main()

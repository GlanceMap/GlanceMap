"""Regression cases for the check that view models with dependencies are created through their Factory."""
import contextlib
import importlib.util
import io
import tempfile
import unittest
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parents[1]
SPEC = importlib.util.spec_from_file_location("check_viewmodel_factories", SCRIPTS / "check-viewmodel-factories.py")
CHECK = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(CHECK)

MAIN = "glancemapcompanionapp/src/main/java/demo"
ANDROID_TEST = "glancemapcompanionapp/src/androidTest/java/demo"

MODELS = """
import androidx.lifecycle.ViewModel

internal class NeedsDeps internal constructor(
    private val deps: NeedsDepsDependencies,
) : ViewModel() {
    companion object { val Factory = TODO() }
}

internal class LambdaDeps(
    private val load: (Int) -> String,
) : ViewModel()

class NoDeps : ViewModel()
"""


class ViewModelFactoryCheckTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        self.write(f"{MAIN}/Models.kt", MODELS)

    def tearDown(self):
        self.tmp.cleanup()

    def write(self, path: str, text: str):
        file = self.root / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(text, encoding="utf-8")

    def screen(self, body: str, imports: str = "import androidx.lifecycle.viewmodel.compose.viewModel"):
        self.write(f"{MAIN}/Screen.kt", f"{imports}\n\n@Composable\nfun Screen() {{\n{body}\n}}\n")

    def run_check(self) -> tuple[int, str]:
        errors = io.StringIO()
        with contextlib.redirect_stderr(errors):
            code = CHECK.main(self.root)
        return code, errors.getvalue()

    def test_constructor_parameters_decide_which_view_models_need_a_factory(self):
        sources = {path: path.read_text() for path in CHECK.kotlin_files(self.root)}

        self.assertEqual({"NeedsDeps", "LambdaDeps"}, CHECK.view_models_needing_factory(sources))

    def test_declared_type_without_factory_fails_with_file_and_line(self):
        self.screen("    val model: NeedsDeps = viewModel()")

        code, errors = self.run_check()

        self.assertEqual(1, code)
        self.assertIn(f"{MAIN}/Screen.kt:5: viewModel() creates NeedsDeps without factory =", errors)

    def test_type_argument_without_factory_fails_in_instrumentation_tests_too(self):
        self.write(
            f"{ANDROID_TEST}/ScreenTest.kt",
            "import androidx.lifecycle.viewmodel.compose.viewModel\n\nval panel = Panel(model = viewModel<LambdaDeps>())\n",
        )

        code, errors = self.run_check()

        self.assertEqual(1, code)
        self.assertIn("creates LambdaDeps without factory =", errors)

    def test_factory_passed_on_any_line_passes(self):
        self.screen(
            "    val model: NeedsDeps =\n"
            "        viewModel(\n"
            "            viewModelStoreOwner = activity,\n"
            "            factory = NeedsDeps.Factory,\n"
            "        )"
        )

        self.assertEqual(0, self.run_check()[0])

    def test_view_model_without_dependencies_may_use_the_default_factory(self):
        self.screen("    val model: NoDeps = viewModel()")

        self.assertEqual(0, self.run_check()[0])

    def test_import_alias_is_checked(self):
        self.screen(
            "    val model: NeedsDeps = composeViewModel()",
            imports="import androidx.lifecycle.viewmodel.compose.viewModel as composeViewModel",
        )

        code, errors = self.run_check()

        self.assertEqual(1, code)
        self.assertIn("composeViewModel() creates NeedsDeps", errors)

    def test_call_of_unknown_type_must_pass_a_factory(self):
        self.screen("    Panel(model = viewModel())")

        code, errors = self.run_check()

        self.assertEqual(1, code)
        self.assertIn("creates a view model of unknown type", errors)

    def test_files_without_the_compose_import_are_ignored(self):
        self.screen("    val model: NeedsDeps = viewModel()", imports="")

        self.assertEqual(0, self.run_check()[0])

    def test_function_named_view_model_is_not_a_call(self):
        self.screen("    fun viewModel(): NeedsDeps = TODO()")

        self.assertEqual(0, self.run_check()[0])


if __name__ == "__main__":
    unittest.main()

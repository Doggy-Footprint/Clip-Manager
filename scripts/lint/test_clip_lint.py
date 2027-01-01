import subprocess
import sys
import tempfile
import textwrap
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import clip_lint
import comments

PKG = "com/doggy/clip_manager"


class Repo:
    def __init__(self, tmp: str):
        self.root = Path(tmp)
        subprocess.run(["git", "init", "-q"], cwd=self.root, check=True)
        for f, body in {
            "core/model/build.gradle.kts": "",
            f"core/model/src/main/java/{PKG}/core/model/Entry.kt": "package com.doggy.clip_manager.core.model\nclass Entry\n",
            "core/database/build.gradle.kts": "",
            f"core/database/src/main/java/{PKG}/core/database/Db.kt": "package com.doggy.clip_manager.core.database\nclass Db\n",
            "feature/alpha/build.gradle.kts": "dependencies { implementation(projects.core.model) }\n",
            f"feature/alpha/src/main/java/{PKG}/feature/alpha/Alpha.kt": "package com.doggy.clip_manager.feature.alpha\nimport com.doggy.clip_manager.core.model.Entry\nclass Alpha\n",
            "feature/beta/build.gradle.kts": "dependencies { implementation(projects.core.model) }\n",
            f"feature/beta/src/main/java/{PKG}/feature/beta/Beta.kt": "package com.doggy.clip_manager.feature.beta\nimport com.doggy.clip_manager.core.model.Entry\nclass Beta\n",
            "app/build.gradle.kts": "",
        }.items():
            self.write(f, body)

    def write(self, rel: str, body: str) -> None:
        path = self.root / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(textwrap.dedent(body), encoding="utf-8")

    def rules(self) -> list[str]:
        return sorted(v.rule for v in clip_lint.lint_repo(self.root)[1])

    def run(self, *args: str) -> tuple[int, str]:
        proc = subprocess.run(
            [sys.executable, "-I", clip_lint.__file__, "--root", str(self.root), *args],
            capture_output=True, text=True,
        )
        return proc.returncode, proc.stdout + proc.stderr

    def commit(self) -> str:
        git = ["git", "-c", "user.email=t@t", "-c", "user.name=t"]
        subprocess.run(["git", "add", "-A"], cwd=self.root, check=True)
        subprocess.run([*git, "commit", "-qm", "x"], cwd=self.root, check=True)
        return subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=self.root, text=True).strip()


def kt(module: str, name: str, body: str) -> tuple[str, str]:
    pkg = module.replace("/", ".")
    return f"{module}/src/main/java/{PKG}/{module}/{name}.kt", f"package com.doggy.clip_manager.{pkg}\n" + textwrap.dedent(body)


class RuleTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.repo = Repo(self.tmp.name)

    def tearDown(self):
        self.tmp.cleanup()

    def assert_only(self, rule: str, count: int = 1):
        self.assertEqual(self.repo.rules(), [rule] * count)

    def test_clean_fixture_has_no_violations(self):
        self.assertEqual(self.repo.rules(), [])

    def test_feature_importing_other_feature(self):
        self.repo.write(*kt("feature/alpha", "Uses", "import com.doggy.clip_manager.feature.beta.Beta\n"))
        self.assert_only("iso/feature-to-feature")

    def test_feature_gradle_dep_on_other_feature(self):
        self.repo.write("feature/alpha/build.gradle.kts", "dependencies { implementation(projects.feature.beta) }\n")
        self.assert_only("iso/feature-to-feature")

    def test_core_importing_feature(self):
        self.repo.write(*kt("core/model", "Back", "import com.doggy.clip_manager.feature.alpha.Alpha\n"))
        self.assert_only("iso/core-to-feature")

    def test_extension_api_reaches_only_model_and_designsystem(self):
        cases = [
            ("model and designsystem", "dependencies {\n api(projects.core.model)\n api(projects.core.designsystem)\n}\n",
             "import com.doggy.clip_manager.core.model.Entry\nimport com.doggy.clip_manager.core.designsystem.Theme\n", []),
            ("gradle dependency on core:data", "dependencies { api(projects.core.data) }\n", "", ["iso/extension-api-scope"]),
            ("import from core:database", "", "import com.doggy.clip_manager.core.database.Db\n", ["iso/extension-api-scope"]),
        ]
        for case, gradle, imports, expected in cases:
            with self.subTest(case), tempfile.TemporaryDirectory() as tmp:
                repo = Repo(tmp)
                repo.write("core/designsystem/build.gradle.kts", "")
                repo.write(f"core/designsystem/src/main/java/{PKG}/core/designsystem/Theme.kt",
                           "package com.doggy.clip_manager.core.designsystem\nclass Theme\n")
                repo.write("core/data/build.gradle.kts", "")
                repo.write(f"core/data/src/main/java/{PKG}/core/data/Repo.kt", "package com.doggy.clip_manager.core.data\nclass Repo\n")
                repo.write("core/extension-api/build.gradle.kts", gradle)
                repo.write(f"core/extension-api/src/main/java/{PKG}/core/extension/Api.kt",
                           "package com.doggy.clip_manager.core.extension\n" + imports + "interface Api\n")
                self.assertEqual(repo.rules(), expected)

    def test_feature_reaching_database(self):
        self.repo.write(*kt("feature/beta", "Dao", "import com.doggy.clip_manager.core.database.Db\n"))
        self.assertIn("iso/feature-to-database", self.repo.rules())

    def test_app_naming_feature(self):
        self.repo.write("app/build.gradle.kts", 'dependencies { implementation(project(":feature:alpha")) }\n')
        self.assert_only("iso/app-names-feature")

    def test_core_with_single_feature_consumer(self):
        self.repo.write(*kt("feature/beta", "Dao", "import com.doggy.clip_manager.core.database.Db\n"))
        self.assertEqual(self.repo.rules(), ["iso/feature-to-database", "iso/single-consumer-core"])

    def test_feature_resource_without_prefix(self):
        self.repo.write("feature/alpha/src/main/res/values/strings.xml",
                        '<resources>\n<string name="feature_alpha_ok">a</string>\n<string name="title">b</string>\n</resources>\n')
        self.assert_only("iso/res-prefix")

    def test_suppression(self):
        self.repo.write(*kt("feature/alpha", "S", '@Suppress("UNCHECKED_CAST")\nfun f() = 1\n'))
        self.assert_only("fp/suppression")

    def test_skipped_test(self):
        self.repo.write(f"feature/alpha/src/test/java/{PKG}/feature/alpha/T.kt", "class T {\n  @Ignore fun t() {}\n}\n")
        self.assert_only("fp/test-skip")

    def test_compose_wait_until_in_a_local_test(self):
        self.repo.write(
            f"feature/alpha/src/test/java/{PKG}/feature/alpha/T.kt",
            "fun t(rule: ComposeTestRule) {\n  rule.waitUntil(1_000) { done }\n  with(rule) { waitUntil { done } }\n}\n",
        )
        self.assert_only("fp/compose-wait-until", 2)

    def test_waits_that_run_the_main_looper_are_allowed(self):
        self.repo.write(
            f"feature/alpha/src/test/java/{PKG}/feature/alpha/T.kt",
            "fun t(rule: ComposeTestRule) {\n  rule.waitRunningMain(1_000) { done }\n"
            "  rule.waitUntilAtLeastOneExists(matcher)\n  awaitUntil { done }\n}\n",
        )
        self.repo.write(*kt("core/testing", "W", "fun ComposeTestRule.w(c: () -> Boolean) = waitUntil(1_000) { c() }\n"))
        self.repo.write(
            f"feature/alpha/src/androidTest/java/{PKG}/feature/alpha/I.kt",
            "fun i(rule: ComposeTestRule) = rule.waitUntil(1_000) { done }\n",
        )
        self.assertEqual(self.repo.rules(), [])

    def test_compose_rule_of_androidx_in_a_test(self):
        builds = [
            "import androidx.compose.ui.test.junit4.createComposeRule",
            "import androidx.compose.ui.test.junit4.createAndroidComposeRule as activityRule",
            "import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule",
            "import androidx.compose.ui.test.junit4.*",
            "val compose = androidx.compose.ui.test.junit4.createComposeRule()",
            "val compose = AndroidComposeTestRule(ActivityScenarioRule(Screen::class.java)) { it.screen() }",
            "fun shows() = runComposeUiTest { }",
            "fun shows() = runAndroidComposeUiTest<Screen> { }",
        ]
        for source_set in ("test", "androidTest"):
            for build in builds:
                with self.subTest(build, source_set=source_set), tempfile.TemporaryDirectory() as tmp:
                    repo = Repo(tmp)
                    repo.write(f"feature/alpha/src/{source_set}/java/{PKG}/feature/alpha/RuleTest.kt", build + "\n")
                    self.assertEqual(repo.rules(), ["fp/compose-rule"])

    def test_compose_rule_of_core_testing_is_allowed(self):
        self.repo.write(f"feature/alpha/src/test/java/{PKG}/feature/alpha/RuleTest.kt", """\
            import androidx.compose.ui.test.junit4.AndroidComposeTestRule
            import androidx.compose.ui.test.junit4.StateRestorationTester
            import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
            class RuleTest {
                val compose = createAndroidComposeRule<Screen>()
                fun AndroidComposeTestRule<*, Screen>.show() = Unit
            }
            class Harness(private val rule: AndroidComposeTestRule<*, Screen>)
            """)
        self.assertEqual(self.repo.rules(), [])

    def test_sleep_in_a_robolectric_test(self):
        self.repo.write(
            f"feature/alpha/src/test/java/{PKG}/feature/alpha/T.kt",
            "@RunWith(RobolectricTestRunner::class)\nclass T {\n  fun poll() {\n    while (!done) Thread.sleep(5)\n  }\n}\n",
        )
        self.assert_only("fp/robolectric-sleep")

    def test_sleep_outside_a_robolectric_test_is_allowed(self):
        self.repo.write(
            f"feature/alpha/src/test/java/{PKG}/feature/alpha/J.kt",
            "class J {\n  fun typeSlowly() = Thread.sleep(5)\n}\n",
        )
        self.repo.write(*kt("core/testing", "W", "fun awaitRunningMain() {\n  Thread.sleep(5)\n}\n"))
        self.repo.write(
            f"feature/alpha/src/test/java/{PKG}/feature/alpha/R.kt",
            "@RunWith(RobolectricTestRunner::class)\nclass R {\n  fun t() = awaitRunningMain(1_000) { done }\n}\n",
        )
        self.assertEqual(self.repo.rules(), [])

    def test_spec_code_in_a_test_name(self):
        self.repo.write(f"feature/alpha/src/test/java/{PKG}/feature/alpha/T.kt", (
            "class T {\n"
            "  @Test fun open_V1_showsTheFile() {}\n"
            "  @Test\n  fun seek_c3_movesBack() = Unit\n"
            "  @Test\n  @Config(sdk = [29])\n  fun restore_obligationV2_normal_field01_keepsTheEntry() {}\n"
            "}\n"
        ))
        self.repo.write(f"feature/alpha/src/androidTest/java/{PKG}/feature/alpha/A.kt", "class A {\n  @Test fun play_PL9_resumes() {}\n}\n")
        self.assert_only("fp/spec-code-test-name", 4)

    def test_test_names_without_spec_codes_are_allowed(self):
        self.repo.write(f"feature/alpha/src/test/java/{PKG}/feature/alpha/T.kt", (
            "class T {\n"
            "  @Test fun open_mp4_playsTheFile() {}\n"
            "  @Test fun volumes_onAndroid10_listsTheCard() {}\n"
            "  @Test fun decode_h264Stream_showsTheFirstFrame() {}\n"
            "  @Test fun formatSize_exactlyOneMiBIsOneMegabyte() {}\n"
            "  fun fixture_V1() {}\n"
            "}\n"
        ))
        self.repo.write(*kt("feature/alpha", "M", "fun decode_V1() = 1\n"))
        self.assertEqual(self.repo.rules(), [])

    def test_stub(self):
        self.repo.write(*kt("feature/alpha", "S", 'fun f(): Int = TODO("later")\n'))
        self.assert_only("fp/stub")

    def test_swallowed_generic_catch(self):
        self.repo.write(*kt("feature/alpha", "S", "fun f(): List<Int> = try {\n  load()\n} catch (e: Exception) {\n  emptyList()\n}\n"))
        self.assert_only("fp/swallow-generic-catch")

    def test_specific_catch_is_allowed(self):
        self.repo.write(*kt("feature/alpha", "S", "fun f(): Int? = try {\n  load()\n} catch (_: java.io.IOException) {\n  null\n}\n"))
        self.assertEqual(self.repo.rules(), [])

    def test_god_file_counts_excess_lines(self):
        self.repo.write(*kt("feature/alpha", "Big", "val x = 1\n" * (clip_lint.GOD_FILE_LINES + 2)))
        self.assert_only("fp/god-file", 3)

    def test_god_file_counts_excess_lines_of_native_sources(self):
        long_body = "int x;\n" * (clip_lint.GOD_FILE_LINES + 2)
        for name in ("Player.cpp", "Player.h", "codec.c", "Clock.hpp"):
            with self.subTest(name=name):
                root = Path(self.tmp.name) / name
                root.mkdir()
                repo = Repo(str(root))
                repo.write(f"feature/alpha/src/main/cpp/player/{name}", long_body)
                self.assertEqual(repo.rules(), ["fp/god-file"] * 2)

    def test_god_file_skips_native_host_tests_and_short_native_sources(self):
        long_body = "int x;\n" * (clip_lint.GOD_FILE_LINES + 2)
        self.repo.write("feature/alpha/src/main/cpp/test/seek_test.cpp", long_body)
        self.repo.write("feature/alpha/src/main/cpp/player/tests/clock_test.cpp", long_body)
        self.repo.write("feature/alpha/src/main/cpp/player/Short.cpp", "int x;\n" * clip_lint.GOD_FILE_LINES)
        self.repo.write("feature/alpha/src/test/cpp/Big.cpp", long_body)
        self.assertEqual(self.repo.rules(), [])

    def test_comments_in_every_language(self):
        self.repo.write(*kt("feature/alpha", "C", "// line\n/** kdoc */\nval x = 1 /* inline */\n"))
        self.repo.write("feature/alpha/src/main/res/values/strings.xml", "<resources>\n<!-- note -->\n</resources>\n")
        self.repo.write("scripts/run.sh", "#!/usr/bin/env bash\n# note\necho hi\n")
        self.repo.write("scripts/tool.py", '"""doc"""\nx = 1  # note\n')
        self.assertEqual(self.repo.rules(), ["fp/comment"] * 7)

    def test_comments_in_the_newly_covered_languages(self):
        self.repo.write("gradlew", "#!/bin/sh\n# note\nexec java\n")
        self.repo.write("scripts/win.bat", "@echo off\nrem note\n@REM other\n:: third\necho rem x\n")
        self.repo.write("docs/guide.md", "# Title\n<!-- note -->\ntext\n")
        self.repo.write(".editorconfig", "# note\nroot = true\n")
        self.repo.write(".gitattributes", "# note\n* text=auto\n")
        self.assertEqual(self.repo.rules(), ["fp/comment"] * 7)

    def test_batch_keeps_echo_and_labels_that_merely_contain_rem(self):
        self.repo.write("scripts/win.bat", "@echo off\necho rem x\nset REMOTE=1\n:label\nremote.exe\n")
        self.assertEqual(self.repo.rules(), [])

    def test_markdown_code_is_not_a_comment(self):
        self.repo.write("docs/fence.md", "```html\n<!-- in a fence -->\n```\n~~~\n<!-- tilde fence -->\n~~~\nuse `<!-- inline -->` here\n")
        self.assertEqual(self.repo.rules(), [])

    def test_markdown_comment_after_a_closed_fence_is_a_comment(self):
        self.repo.write("docs/fence.md", "```\n<!-- hidden -->\n```\n<!-- real -->\n")
        self.assert_only("fp/comment")

    def test_strip_keeps_batch_structure(self):
        source = "@echo off\nrem note\n:: more\necho rem x\n"
        self.assertEqual(comments.strip(source, comments.spans(source, "batch")), "@echo off\necho rem x\n")

    def test_strip_keeps_markdown_fences(self):
        source = "# Title\n\n<!-- note -->\n\n```\n<!-- kept -->\n```\n"
        self.assertEqual(comments.strip(source, comments.spans(source, "md")), "# Title\n\n```\n<!-- kept -->\n```\n")

    def test_strip_keeps_the_gradlew_shebang(self):
        source = "#!/bin/sh\n# note\nexec java\n"
        self.assertEqual(comments.strip(source, comments.spans(source, comments.language("gradlew"))), "#!/bin/sh\nexec java\n")

    def test_comment_markers_inside_strings_are_code(self):
        body = (
            'val u = "https://example.com/*x*/"\n'
            'val t = "${if (true) "a//b" else "c"} // still string"\n'
            'val r = """raw // text ${"/*"} end"""\n'
            'val q = """x"y // z"""\n'
            "val c = '/'\n"
        )
        self.repo.write(*kt("feature/alpha", "S", body))
        self.assertEqual(self.repo.rules(), [])

    def test_strip_removes_comments_and_the_lines_they_leave_empty(self):
        source = (
            "package p\n\n"
            "/** Doc. */\n"
            "class A {\n"
            "    // leading\n"
            "\n"
            "    val x = 1 // trailing\n"
            "    /* a\n"
            "       b */\n"
            '    val u = "http://x"\n'
            "\n"
            "    // closing\n"
            "}\n"
        )
        expected = 'package p\n\nclass A {\n    val x = 1\n    val u = "http://x"\n}\n'
        self.assertEqual(comments.strip(source, comments.spans(source, "c")), expected)

    def test_strip_keeps_shebang(self):
        source = "#!/usr/bin/env bash\n# note\nset -e\n"
        self.assertEqual(comments.strip(source, comments.spans(source, "hash")), "#!/usr/bin/env bash\nset -e\n")

    def test_run_catching_around_a_suspend_call(self):
        self.repo.write(*kt("feature/alpha", "Repo", "class Repo {\n  suspend fun load(): Int = 1\n}\n"))
        self.repo.write(*kt("feature/alpha", "Use", (
            "suspend fun a(r: Repo) = runCatching { r.load() }\n"
            "suspend fun b() = runCatching<Int> { withContext(io) { 1 } }\n"
            "suspend fun <T> c(fetch: suspend () -> T) = runCatching { fetch() }\n"
        )))
        self.assert_only("fp/run-catching-suspend", 3)

    def test_run_catching_without_suspend_calls_is_allowed(self):
        self.repo.write(*kt("feature/alpha", "Dao", "interface Dao {\n  suspend fun get(id: Int): Int\n}\n"))
        self.repo.write(*kt("feature/alpha", "Use", (
            'fun a(s: String) = runCatching { s.toInt() }\n'
            'fun b(m: Map<String, Int>) = runCatching { m.get("k") }\n'
        )))
        self.assertEqual(self.repo.rules(), [])

    def test_fingerprint_entity_outside_shared_database(self):
        entity = '@Entity(tableName = "tag")\ndata class TagEntity(\n  @PrimaryKey val id: Long,\n  @ColumnInfo(name = "fingerprint") val fingerprint: String,\n)\n'
        self.repo.write(*kt("feature/alpha", "TagEntity", entity))
        self.repo.write(*kt("core/database", "Shared", entity.replace("TagEntity", "SharedEntity")))
        self.repo.write(*kt("feature/beta", "Own", '@Entity\ndata class PlaybackEntity(@PrimaryKey val path: String, val positionMs: Long)\n'))
        self.assert_only("iso/shared-file-metadata")

    def test_non_null_assert_in_main_only(self):
        self.repo.write(*kt("feature/alpha", "N", "fun f(x: Int?) = x!!\n"))
        self.repo.write(f"feature/alpha/src/test/java/{PKG}/feature/alpha/T.kt", "fun t(x: Int?) = x!!\n")
        self.assert_only("fp/non-null-assert")


class BaselineTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.repo = Repo(self.tmp.name)
        self.repo.write(*kt("feature/alpha", "S", '@Suppress("A")\nfun f() = 1\n@Suppress("B")\nfun g() = 2\n'))

    def tearDown(self):
        self.tmp.cleanup()

    def test_new_violation_fails_and_baseline_absorbs_existing(self):
        code, out = self.repo.run()
        self.assertEqual(code, 1, out)
        self.assertIn("[fp/suppression]", out)
        code, out = self.repo.run("--update-baseline")
        self.assertEqual(code, 0, out)
        self.assertTrue((self.repo.root / "feature/alpha/lint-baseline.txt").exists())

    def test_fixing_a_violation_demands_a_tighter_baseline(self):
        self.repo.run("--update-baseline")
        self.repo.write(*kt("feature/alpha", "S", '@Suppress("A")\nfun f() = 1\n'))
        code, out = self.repo.run()
        self.assertEqual(code, 1)
        self.assertIn("improved 2 -> 1", out)

    def test_adding_beyond_baseline_fails(self):
        self.repo.run("--update-baseline")
        self.repo.write(*kt("feature/alpha", "T", '@Suppress("C")\nfun h() = 3\n'))
        code, out = self.repo.run()
        self.assertEqual(code, 1)
        self.assertIn("T.kt:2: [fp/suppression]", out)

    def test_comments_are_never_baselined(self):
        self.repo.write(*kt("feature/beta", "C", "val x = 1 // note\n"))
        code, out = self.repo.run("--update-baseline")
        self.assertEqual(code, 1, out)
        self.assertIn("[fp/comment]", out)
        self.assertIn("--strip-comments", out)
        self.assertFalse((self.repo.root / "feature/beta/lint-baseline.txt").exists())
        code, out = self.repo.run()
        self.assertEqual(code, 1, out)
        self.assertIn("[fp/comment]", out)

    def test_a_stale_comment_baseline_entry_cannot_trip_the_growth_guard(self):
        lint = self.repo.root / clip_lint.LINT_PATH
        lint.parent.mkdir(parents=True)
        lint.write_text(Path(clip_lint.__file__).read_text())
        self.repo.run("--update-baseline")
        self.repo.write("feature/beta/lint-baseline.txt", "fp/comment\tfeature/beta/gone.kt\t1\n")
        self.repo.commit()
        self.repo.write("feature/beta/lint-baseline.txt", "fp/comment\tfeature/beta/gone.kt\t2\n")
        code, out = self.repo.run()
        self.assertEqual(code, 0, out)
        self.assertNotIn("guard/baseline-growth", out)

    def test_a_handwritten_comment_baseline_does_not_excuse_the_comment(self):
        path, body = kt("feature/beta", "C", "val x = 1 // note\n")
        self.repo.write(path, body)
        self.repo.write("feature/beta/lint-baseline.txt", f"fp/comment\t{path}\t1\n")
        code, out = self.repo.run()
        self.assertEqual(code, 1, out)
        self.assertIn("[fp/comment]", out)

    def test_raising_a_committed_baseline_fails_the_guard(self):
        lint = self.repo.root / clip_lint.LINT_PATH
        lint.parent.mkdir(parents=True)
        lint.write_text(Path(clip_lint.__file__).read_text())
        self.repo.run("--update-baseline")
        self.repo.commit()
        self.repo.write(*kt("feature/alpha", "T", '@Suppress("C")\nfun h() = 3\n'))
        self.repo.run("--update-baseline")
        code, out = self.repo.run()
        self.assertEqual(code, 1)
        self.assertIn("[guard/baseline-growth]", out)

    def test_a_rule_new_since_the_base_may_baseline_what_already_exists(self):
        lint = self.repo.root / clip_lint.LINT_PATH
        lint.parent.mkdir(parents=True)
        lint.write_text(Path(clip_lint.__file__).read_text().replace('    "fp/suppression":', '    "fp/renamed-away":'))
        self.repo.commit()
        code, out = self.repo.run("--update-baseline")
        self.assertEqual(code, 0, out)

    def test_moving_a_baselined_file_to_another_module_keeps_its_allowance(self):
        lint = self.repo.root / clip_lint.LINT_PATH
        lint.parent.mkdir(parents=True)
        lint.write_text(Path(clip_lint.__file__).read_text())
        source = '@Suppress("A")\nfun f() = 1\n@Suppress("B")\nfun g() = 2\n' + "".join(f"val v{i} = {i}\n" for i in range(30))
        self.repo.write(*kt("feature/alpha", "S", source))
        self.repo.run("--update-baseline")
        self.repo.commit()
        old, _ = kt("feature/alpha", "S", source)
        new, moved = kt("feature/beta", "S", source)
        (self.repo.root / old).unlink()
        self.repo.write(new, moved)
        subprocess.run(["git", "add", "-A"], cwd=self.repo.root, check=True)
        self.repo.run("--update-baseline")
        code, out = self.repo.run()
        self.assertEqual(code, 0, out)
        self.repo.write(new, moved + '@Suppress("C")\nfun h() = 3\n')
        self.repo.run("--update-baseline")
        code, out = self.repo.run()
        self.assertEqual(code, 1)
        self.assertIn("allowance grew 2 -> 3", out)


class ChangeScopeTest(unittest.TestCase):
    def test_a_change_stays_in_one_feature_or_in_core_and_app(self):
        alpha = f"feature/alpha/src/main/java/{PKG}/feature/alpha/A.kt"
        beta = f"feature/beta/src/main/java/{PKG}/feature/beta/B.kt"
        core = f"core/model/src/main/java/{PKG}/core/model/M.kt"
        app = f"app/src/main/java/{PKG}/App.kt"
        alpha_test = f"feature/alpha/src/test/java/{PKG}/feature/alpha/AT.kt"
        beta_test = f"feature/beta/src/test/java/{PKG}/feature/beta/BT.kt"
        beta_golden = "feature/beta/src/test/screenshots/Bar_phone.png"
        cases = [
            ("one feature with its tests, build file, docs and scripts",
             [alpha, alpha_test, "feature/alpha/build.gradle.kts", "feature/alpha/lint-baseline.txt", "README.md", "gradle/libs.versions.toml", "scripts/run.sh"], None),
            ("core and app with the feature tests and screenshots they break", [core, app, alpha_test, beta_test, beta_golden], None),
            ("tests only, across every unit", [alpha_test, beta_test, f"core/model/src/test/java/{PKG}/core/model/MT.kt", f"app/src/test/java/{PKG}/AppT.kt"], None),
            ("two features", [alpha, beta], "main code of feature/alpha, feature/beta"),
            ("a feature's build file and another feature", ["feature/alpha/build.gradle.kts", beta], "main code of feature/alpha, feature/beta"),
            ("a feature and core", [alpha, core, alpha_test], "main code of feature/alpha and of core/model"),
            ("a feature and app", [alpha, app], "main code of feature/alpha and of app"),
            ("a feature and another feature's screenshots", [alpha, beta_golden], "main code of feature/alpha and files of feature/beta"),
            ("a feature and a core test", [alpha, f"core/model/src/test/java/{PKG}/core/model/MT.kt"], "main code of feature/alpha and files of core/model"),
            ("a feature and the baselines of other units",
             [alpha, "core/model/lint-baseline.txt", "feature/beta/lint-baseline.txt", "app/lint-baseline.txt"], None),
            ("a feature and another feature's baseline and source",
             [alpha, "feature/beta/lint-baseline.txt", beta_test], "main code of feature/alpha and files of feature/beta"),
        ]
        for case, paths, expected in cases:
            with self.subTest(case):
                self.assertEqual(clip_lint.change_scope_problem(paths), expected)

    def test_the_commits_since_the_base_are_judged_and_uncommitted_work_is_not(self):
        cases = [
            ("a feature and core committed", True, [("feature/alpha", "More"), ("core/model", "Extra")], 1),
            ("one feature committed", True, [("feature/alpha", "More")], 0),
            ("a feature and core only staged", False, [("feature/alpha", "More"), ("core/model", "Extra")], 0),
        ]
        for case, commit, files, expected in cases:
            with self.subTest(case), tempfile.TemporaryDirectory() as tmp:
                repo = Repo(tmp)
                base = repo.commit()
                for module, name in files:
                    repo.write(*kt(module, name, f"class {name}\n"))
                if commit:
                    repo.commit()
                    code, out = repo.run("--against", base)
                else:
                    subprocess.run(["git", "add", "-A"], cwd=repo.root, check=True)
                    code, out = repo.run()
                self.assertEqual(code, expected, out)
                self.assertEqual("[iso/one-unit-per-change]" in out, expected == 1, out)

    def test_a_feature_change_may_lower_a_core_baseline_but_never_raise_one(self):
        alpha_main = f"feature/alpha/src/main/java/{PKG}/feature/alpha/Alpha.kt"
        cases = [
            ("drops the only import of a core module", "import com.doggy.clip_manager.core.model.Entry\n", 0, None),
            ("starts the only import of a core module", "import com.doggy.clip_manager.core.model.Entry\nimport com.doggy.clip_manager.core.extra.Extra\nimport com.doggy.clip_manager.core.database.Db\n",
             1, "core/database/build.gradle.kts: [guard/baseline-growth]"),
        ]
        for case, imports, expected, failure in cases:
            with self.subTest(case), tempfile.TemporaryDirectory() as tmp:
                repo = Repo(tmp)
                lint = repo.root / clip_lint.LINT_PATH
                lint.parent.mkdir(parents=True)
                lint.write_text(Path(clip_lint.__file__).read_text())
                repo.write("core/extra/build.gradle.kts", "")
                repo.write(*kt("core/extra", "Extra", "class Extra\n"))
                repo.write(alpha_main, "package com.doggy.clip_manager.feature.alpha\nimport com.doggy.clip_manager.core.extra.Extra\nclass Alpha\n")
                repo.run("--update-baseline")
                self.assertTrue((repo.root / "core/extra/lint-baseline.txt").exists())
                base = repo.commit()
                repo.write(alpha_main, "package com.doggy.clip_manager.feature.alpha\n" + imports + "class Alpha\n")
                repo.run("--update-baseline")
                repo.commit()
                code, out = repo.run("--against", base)
                self.assertEqual(code, expected, out)
                self.assertNotIn("[iso/one-unit-per-change]", out)
                if failure:
                    self.assertIn(failure, out)
                else:
                    self.assertFalse((repo.root / "core/extra/lint-baseline.txt").exists())


if __name__ == "__main__":
    unittest.main()

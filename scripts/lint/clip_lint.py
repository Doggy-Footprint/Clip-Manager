#!/usr/bin/env python3
from __future__ import annotations

import argparse
import re
import subprocess
import sys
from collections import Counter, defaultdict
from dataclasses import dataclass, field
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import comments

ROOT_PACKAGE = "com.doggy.clip_manager"
GOD_FILE_LINES = 400
BASELINE_NAME = "lint-baseline.txt"
NEVER_BASELINED = {"fp/comment"}
LINT_PATH = "scripts/lint/clip_lint.py"
EXTENSION_API = "core/extension-api"
EXTENSION_API_DEPS = {"core/model", "core/designsystem"}

RULES = {
    "iso/feature-to-feature": "A feature must not depend on another feature. Put the shared contract in a core module, or hand off through a registry entry.",
    "iso/core-to-feature": "Core must not depend on a feature. Move the code into the feature, or move the contract down into core.",
    "iso/feature-to-database": "A feature must not reach the database layer. Go through a repository in core:data or the feature's own data package.",
    "iso/app-names-feature": "app must not name a feature. Features register themselves through Hilt multibinding, so adding one never edits app.",
    "iso/extension-api-scope": "core:extension-api may use only core:model and core:designsystem, because every feature compiles against it. Move the shared type into core:model.",
    "iso/single-consumer-core": "Only one feature uses this core module. Move it under that feature so the feature owns it.",
    "iso/shared-file-metadata": "A Room entity keyed by a file fingerprint belongs in core/database, so rekey() can move it with the rest of the file's metadata in one transaction. Keep feature-only state in the feature's own database.",
    "iso/res-prefix": "Feature resources must start with feature_<module>_ so parallel features cannot collide in the merged R.",
    "iso/one-unit-per-change": "A change edits the main code of one feature, or of core and app, never both and never two features. Land the core part alone first, then each feature in its own change. A core change may update the feature tests and screenshots it breaks.",
    "fp/suppression": "FP-4.3: fix the warning instead of suppressing it.",
    "fp/test-skip": "FP-4.2: a skipped or assumed-away test proves nothing. Make the test deterministic or delete it.",
    "fp/spec-code-test-name": "A test name must say what the test checks. A spec code such as V1, PL9, c3, obligationV2, field01 or case4 means nothing without the spec. Name the subject, the condition and the result, and put any code-to-name map in the commit message.",
    "fp/compose-wait-until": "Under Robolectric's paused looper, Compose waitUntil runs the main looper only when its condition reads semantics, so a wait on plain state (a flag, a list, a file) times out at random. Call waitRunningMain from core:testing, which idles the main looper on every poll.",
    "fp/compose-rule": "The Compose test rules of androidx resume an effect on the thread that finished its background work, so a test updates the screen off the main thread and fails at random, which the app never does. Import createComposeRule, createAndroidComposeRule or createEmptyComposeRule from com.doggy.clip_manager.core.testing.compose.",
    "fp/robolectric-sleep": "A Robolectric test that sleeps is waiting on real threads. With MainDispatcherRule, view-model code resumes on those worker threads, so the test reads state between steps that share one Main thread in the app. Without the rule, nothing on the main looper runs while it sleeps. Drop MainDispatcherRule and wait with awaitRunningMain or waitRunningMain from core:testing, which idle the main looper on every poll.",
    "fp/stub": "FP-4.5: stubs and TODO markers ship unfinished work. Implement it or remove the call path.",
    "fp/run-catching-suspend": "FP-1.2: runCatching around a suspend call also catches CancellationException, so a cancelled coroutine turns into a failure. Use try/catch for the specific exception the call throws.",
    "fp/swallow-generic-catch": "FP-1.2: catching Exception/Throwable and returning a default hides bugs and coroutine cancellation. Catch the specific exception at the boundary, or let it propagate.",
    "fp/god-file": f"FP-2.3: a Kotlin or C/C++ source file is over {GOD_FILE_LINES} lines (count = excess lines). Split by responsibility instead of appending.",
    "fp/comment": "FP-7.1/7.2: comments are not allowed. Say it in code (names, types, tests) or in the commit message. Run scripts/lint/clip_lint.py --strip-comments.",
    "fp/non-null-assert": "FP-4.4: `!!` overrides the type system. Narrow the type at the boundary so the value is non-null by construction.",
}


@dataclass(frozen=True)
class Violation:
    rule: str
    module: str
    file: str
    line: int
    detail: str = ""


@dataclass
class Module:
    path: str
    kind: str
    files: list[str] = field(default_factory=list)
    packages: set[str] = field(default_factory=set)

    @property
    def name(self) -> str:
        return self.path.rsplit("/", 1)[-1]

    @property
    def gradle_path(self) -> str:
        return ":" + self.path.replace("/", ":")


def tracked_files(root: Path) -> list[str]:
    out = subprocess.check_output(
        ["git", "ls-files", "--cached", "--others", "--exclude-standard"], cwd=root, text=True
    )
    return [f for f in out.splitlines() if (root / f).is_file()]


def discover_modules(files: list[str]) -> list[Module]:
    dirs = sorted(
        f[: -len("/build.gradle.kts")]
        for f in files
        if f.endswith("/build.gradle.kts") and f.split("/")[0] in ("app", "core", "feature", "build-logic")
    )
    modules = [Module(d, d.split("/")[0]) for d in dirs]
    by_depth = sorted(modules, key=lambda m: -len(m.path))
    repo = Module(".", "root")
    for f in files:
        next((m for m in by_depth if f.startswith(m.path + "/")), repo).files.append(f)
    return modules + [repo]


def gradle_project_refs(text: str) -> list[tuple[int, str]]:
    refs = []
    for i, line in enumerate(text.splitlines(), 1):
        for acc in re.findall(r"\bprojects\.([\w.]+)", line):
            parts = [re.sub(r"([A-Z])", lambda c: "-" + c.group(1).lower(), p) for p in acc.split(".")]
            refs.append((i, ":" + ":".join(parts)))
        for path in re.findall(r"project\(\"(:[^\"]+)\"\)", line):
            refs.append((i, path))
    return refs


SUPPRESSION = re.compile(r"@(file:)?Suppress(Lint)?\(")
TEST_SKIP = re.compile(r"@Ignore\b|\bassume(True|False|NotNull|That)\(")
COMPOSE_WAIT_UNTIL = re.compile(r"(?<![\w])waitUntil\s*[({]")
COMPOSE_RULE = re.compile(
    r"\bandroidx\.compose\.ui\.test\.junit4\.(?:v2\.)?(?:create\w*ComposeRule\b|\*)"
    r"|\bAndroidComposeTestRule\s*(?:<[^()]*>)?\("
    r"|\brun\w*ComposeUiTest\b|\bAndroidComposeUiTestEnvironment\b"
)
ROBOLECTRIC_RUNNER = re.compile(r"\bRobolectricTestRunner\b")
THREAD_SLEEP = re.compile(r"\bThread\.sleep\s*\(")
STUB = re.compile(r"\bTODO\(|NotImplementedError")
TEST_ANNOTATION = re.compile(r"@Test\b")
TEST_FUN = re.compile(r"\bfun\s+`?([^`(]+)`?\s*\(")
SPEC_CODE = re.compile(
    r"(?:^|_)(?:[a-z]\d{1,2}[a-z]?|[A-Z]{1,2}\d{1,3}[a-z]?|obligation[A-Za-z0-9]*|field\d+|item\d+|req\d+|case\d+)(?=_|$)"
)
SUSPEND_STDLIB = {
    "withContext", "delay", "await", "awaitAll", "joinAll", "join", "emit", "collect", "collectLatest",
    "yield", "withTimeout", "withTimeoutOrNull", "suspendCancellableCoroutine", "suspendCoroutine",
    "coroutineScope", "supervisorScope", "awaitClose",
}
AMBIGUOUS_CALLS = {"get", "set", "put", "add", "remove", "delete", "insert", "update", "clear", "contains", "invoke"}
SUSPEND_DECL = re.compile(r"\bsuspend\s+fun\s+(?:<[^>]*>\s*)?(?:[\w.]+\.)?(\w+)\s*\(|\b(\w+)\s*:\s*suspend\s*(?:[\w.]+\.)?\(")


def block_after(text: str, start: int) -> str | None:
    head = re.match(r"\s*(<(?:[^<>]|<[^<>]*>)*>)?\s*\{", text[start:])
    if not head:
        return None
    open_at = start + head.end() - 1
    depth = 0
    for i in range(open_at, len(text)):
        if text[i] == "{":
            depth += 1
        elif text[i] == "}":
            depth -= 1
            if depth == 0:
                return text[open_at + 1 : i]
    return None


def run_catching_suspend(text: str, suspend_names: set[str]) -> list[int]:
    calls = re.compile(r"\b(" + "|".join(sorted(suspend_names)) + r")\s*[({<]")
    lines = []
    for m in re.finditer(r"\brunCatching\b", text):
        body = block_after(text, m.end())
        if body is not None and calls.search(body):
            lines.append(text.count("\n", 0, m.start()) + 1)
    return lines


GENERIC_CATCH = re.compile(
    r"catch\s*\(\s*\w+\s*:\s*(?:java\.lang\.)?(?:Exception|Throwable)\s*\)\s*\{\s*"
    r"(?:return(?:@\w+)?\s+)?(?:null|false|true|Unit|0L?|-1L?|\"\"|empty\w*\(\)|listOf\(\))?\s*\}"
)


def test_names(text: str) -> list[tuple[int, str]]:
    lines = text.splitlines()
    names = []
    for i, line in enumerate(lines):
        if TEST_ANNOTATION.search(line):
            for j in range(i, min(i + 4, len(lines))):
                fun = TEST_FUN.search(lines[j])
                if fun:
                    names.append((j + 1, fun.group(1)))
                    break
    return names


SHARED_METADATA_MODULE = "core/database"
FINGERPRINT_ENTITY = re.compile(r"@Entity\b[^{]*?\bclass\s+\w+\s*\((?:[^()]|\([^()]*\))*\bfingerprint\b", re.S)


def lint_kotlin(mod: Module, f: str, text: str, suspend_names: set[str]) -> list[Violation]:
    out: list[Violation] = []
    if mod.path != SHARED_METADATA_MODULE and "/src/main/" in f:
        for m in FINGERPRINT_ENTITY.finditer(text):
            out.append(Violation("iso/shared-file-metadata", mod.path, f, text.count("\n", 0, m.start()) + 1))
    is_main = "/src/main/" in f
    is_local_test = "/src/test/" in f
    is_test = is_local_test or "/src/androidTest/" in f
    is_robolectric_test = is_local_test and ROBOLECTRIC_RUNNER.search(text) is not None
    for i, code in enumerate(text.splitlines(), 1):
        line = code
        if SUPPRESSION.search(line):
            out.append(Violation("fp/suppression", mod.path, f, i, line.strip()))
        if is_test and TEST_SKIP.search(code):
            out.append(Violation("fp/test-skip", mod.path, f, i, line.strip()))
        if is_local_test and COMPOSE_WAIT_UNTIL.search(code):
            out.append(Violation("fp/compose-wait-until", mod.path, f, i, line.strip()))
        if is_test and COMPOSE_RULE.search(code):
            out.append(Violation("fp/compose-rule", mod.path, f, i, line.strip()))
        if is_robolectric_test and THREAD_SLEEP.search(code):
            out.append(Violation("fp/robolectric-sleep", mod.path, f, i, line.strip()))
        if is_main and STUB.search(line):
            out.append(Violation("fp/stub", mod.path, f, i, line.strip()))
        if is_main and "!!" in code:
            out.append(Violation("fp/non-null-assert", mod.path, f, i, line.strip()))
    if is_test:
        for i, name in test_names(text):
            if SPEC_CODE.search(name):
                out.append(Violation("fp/spec-code-test-name", mod.path, f, i, name))
    if is_main:
        for line in run_catching_suspend(text, suspend_names):
            out.append(Violation("fp/run-catching-suspend", mod.path, f, line))
        for m in GENERIC_CATCH.finditer(text):
            out.append(Violation("fp/swallow-generic-catch", mod.path, f, text.count("\n", 0, m.start()) + 1))
        out.extend(god_file(mod, f, text))
    return out


NATIVE_SOURCE = {".c", ".cpp", ".h", ".hpp"}
NATIVE_TEST_DIR = re.compile(r"/src/main/cpp/(?:[^/]+/)*tests?/")


def is_native_main(f: str) -> bool:
    return Path(f).suffix in NATIVE_SOURCE and "/src/main/" in f and not NATIVE_TEST_DIR.search(f)


def god_file(mod: Module, f: str, text: str) -> list[Violation]:
    n = text.count("\n") + (0 if text.endswith("\n") else 1)
    return [Violation("fp/god-file", mod.path, f, GOD_FILE_LINES + 1, f"{n} lines")] * max(0, n - GOD_FILE_LINES)


def owner_of(import_path: str, pkg_owner: dict[str, Module]) -> Module | None:
    parts = import_path.split(".")
    for k in range(len(parts), 0, -1):
        mod = pkg_owner.get(".".join(parts[:k]))
        if mod:
            return mod
    return None


def lint_repo(root: Path) -> tuple[list[Module], list[Violation]]:
    files = tracked_files(root)
    modules = discover_modules(files)
    by_gradle = {m.gradle_path: m for m in modules}
    texts: dict[str, str] = {}
    out: list[Violation] = []
    for m in modules:
        for f in m.files:
            lang = comments.language(f)
            if not lang:
                continue
            raw = (root / f).read_text(encoding="utf-8", errors="replace")
            found = comments.spans(raw, lang)
            out.extend(Violation("fp/comment", m.path, f, raw.count("\n", 0, a) + 1, raw[a:b].strip()[:60]) for a, b in found)
            texts[f] = comments.blank(raw, found)
            pkg = re.search(r"^package\s+([\w.]+)", texts[f], re.M) if f.endswith(".kt") and "/src/main/" in f else None
            if pkg:
                m.packages.add(pkg.group(1))
    pkg_owner = {p: m for m in modules for p in m.packages}
    suspend_names = SUSPEND_STDLIB | {n for f, t in texts.items() if f.endswith(".kt") for pair in SUSPEND_DECL.findall(t) for n in pair if n} - AMBIGUOUS_CALLS

    consumers: dict[str, set[str]] = defaultdict(set)
    for m in modules:
        for f in m.files:
            text = texts.get(f)
            if text is None:
                continue
            if m.kind == "root":
                continue
            if f == f"{m.path}/build.gradle.kts":
                for i, ref in gradle_project_refs(text):
                    dep = by_gradle.get(ref)
                    if dep:
                        out.extend(dependency_violations(m, dep, f, i))
            elif f.endswith(".kt"):
                out.extend(lint_kotlin(m, f, text, suspend_names))
                if "/src/main/" in f:
                    for i, line in enumerate(text.splitlines(), 1):
                        imp = re.match(r"import\s+([\w.]+)", line)
                        dep = owner_of(imp.group(1), pkg_owner) if imp else None
                        if dep and dep is not m:
                            consumers[dep.path].add(m.path)
                            out.extend(dependency_violations(m, dep, f, i))
            elif is_native_main(f):
                out.extend(god_file(m, f, text))
            elif m.kind == "feature" and re.search(r"/src/main/res/values[^/]*/[^/]+\.xml$", f):
                prefix = f"feature_{m.name.replace('-', '_')}_"
                for i, line in enumerate(text.splitlines(), 1):
                    for name in re.findall(r"<(?!item\b)\w[\w-]*\s[^>]*\bname=\"([\w.]+)\"", line):
                        if not name.startswith(prefix):
                            out.append(Violation("iso/res-prefix", m.path, f, i, name))
                    if "tools:ignore" in line:
                        out.append(Violation("fp/suppression", m.path, f, i, line.strip()))
    for m in modules:
        users = consumers.get(m.path, set()) - {"core/testing"}
        if m.kind == "core" and len(users) == 1 and next(iter(users)).startswith("feature/"):
            out.append(Violation("iso/single-consumer-core", m.path, f"{m.path}/build.gradle.kts", 1, f"only {next(iter(users))}"))
    return modules, out


def dependency_violations(src: Module, dep: Module, f: str, line: int) -> list[Violation]:
    rule = None
    if src.kind == "feature" and dep.kind == "feature" and dep is not src:
        rule = "iso/feature-to-feature"
    elif src.kind == "core" and dep.kind in ("feature", "app"):
        rule = "iso/core-to-feature"
    elif src.kind == "feature" and dep.path == "core/database":
        rule = "iso/feature-to-database"
    elif src.kind == "app" and dep.kind == "feature":
        rule = "iso/app-names-feature"
    elif src.path == EXTENSION_API and dep.kind == "core" and dep.path not in EXTENSION_API_DEPS:
        rule = "iso/extension-api-scope"
    return [Violation(rule, src.path, f, line, dep.gradle_path)] if rule else []


def count(violations: list[Violation]) -> dict[str, Counter]:
    per_module: dict[str, Counter] = defaultdict(Counter)
    for v in violations:
        per_module[v.module][(v.rule, v.file)] += 1
    return per_module


def parse_baseline(text: str) -> Counter:
    c: Counter = Counter()
    for line in text.splitlines():
        if line.strip() and not line.startswith("#"):
            rule, f, n = line.split("\t")
            c[(rule, f)] = int(n)
    return c


def render_baseline(c: Counter) -> str:
    return "".join(f"{r}\t{f}\t{n}\n" for (r, f), n in sorted(c.items()) if n > 0 and r not in NEVER_BASELINED)


def git_show(root: Path, rev: str, path: str) -> str | None:
    r = subprocess.run(["git", "show", f"{rev}:{path}"], cwd=root, capture_output=True, text=True)
    return r.stdout if r.returncode == 0 else None


def baselines_at(root: Path, rev: str) -> Counter:

    renames: dict[str, str] = {}
    status = subprocess.run(["git", "diff", "-M", "--name-status", rev], cwd=root, capture_output=True, text=True).stdout
    for line in status.splitlines():
        parts = line.split("\t")
        if parts[0].startswith("R") and len(parts) == 3:
            renames[parts[1]] = parts[2]
    names = subprocess.run(["git", "ls-tree", "-r", "--name-only", rev], cwd=root, capture_output=True, text=True).stdout
    merged: Counter = Counter()
    for path in names.splitlines():
        if path == BASELINE_NAME or path.endswith("/" + BASELINE_NAME):
            for (rule, f), n in parse_baseline(git_show(root, rev, path) or "").items():
                merged[(rule, renames.get(f, f))] += n
    return merged


CHANGE_SCOPE = "iso/one-unit-per-change"


def change_unit(path: str) -> str | None:
    parts = path.split("/")
    if parts[0] in ("core", "feature") and len(parts) > 2:
        return "/".join(parts[:2])
    return "app" if parts[0] == "app" else None


def is_main_code(path: str) -> bool:
    return "/src/main/" in path or path.endswith("/build.gradle.kts")


def change_scope_problem(paths: list[str]) -> str | None:
    units = {p: change_unit(p) for p in paths if not p.endswith("/" + BASELINE_NAME)}
    main_units = {u for p, u in units.items() if u and is_main_code(p)}
    features = sorted(u for u in main_units if u.startswith("feature/"))
    platform = sorted(main_units - set(features))
    if len(features) > 1:
        return "main code of " + ", ".join(features)
    if features and platform:
        return f"main code of {features[0]} and of {', '.join(platform)}"
    if features:
        others = sorted({u for u in units.values() if u and u != features[0]})
        if others:
            return f"main code of {features[0]} and files of {', '.join(others)}"
    return None


def committed_paths(root: Path, against: str) -> list[str]:
    r = subprocess.run(
        ["git", "diff", "--name-only", "--no-renames", f"{against}...HEAD"], cwd=root, capture_output=True, text=True
    )
    return r.stdout.splitlines() if r.returncode == 0 else []


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=None)
    ap.add_argument("--update-baseline", action="store_true")
    ap.add_argument("--strip-comments", action="store_true", help="delete every comment the fp/comment rule finds")
    ap.add_argument("--against", default="HEAD", help="revision the commits since are checked against: baselines may not grow and the commits stay in one unit")
    args = ap.parse_args(argv)
    root = Path(args.root or subprocess.check_output(["git", "rev-parse", "--show-toplevel"], text=True).strip())

    if args.strip_comments:
        changed = 0
        for f in tracked_files(root):
            lang = comments.language(f)
            if lang:
                path = root / f
                raw = path.read_text(encoding="utf-8")
                new = comments.strip(raw, comments.spans(raw, lang))
                if new != raw:
                    path.write_text(new, encoding="utf-8")
                    changed += 1
        print(f"clip-lint: stripped comments from {changed} files")

    modules, violations = lint_repo(root)
    current = count(violations)

    if args.update_baseline:
        written = 0
        for m in modules:
            path = root / m.path / BASELINE_NAME
            body = render_baseline(current.get(m.path, Counter()))
            if body:
                path.write_text(body, encoding="utf-8")
                written += 1
            elif path.exists():
                path.unlink()
        print(f"clip-lint: wrote baselines for {written} modules")

    failures: list[str] = []
    lint_existed = git_show(root, args.against, LINT_PATH) is not None
    baselined: Counter = Counter()
    for m in modules:
        rel = f"{m.path}/{BASELINE_NAME}"
        base_file = root / rel
        base = parse_baseline(base_file.read_text(encoding="utf-8")) if base_file.exists() else Counter()
        cur = current.get(m.path, Counter())
        for key in sorted(set(cur) | set(base)):
            rule, f = key
            if rule in NEVER_BASELINED:
                for v in (v for v in violations if (v.rule, v.file) == key):
                    failures.append(f"{v.file}:{v.line}: [{rule}] {RULES[rule]}" + (f" ({v.detail})" if v.detail else ""))
                continue
            if cur[key] > base[key]:
                hits = [v for v in violations if (v.rule, v.file) == key]
                if base[key] == 0 and rule != "fp/god-file":
                    for v in hits:
                        failures.append(f"{v.file}:{v.line}: [{rule}] {RULES[rule]}" + (f" ({v.detail})" if v.detail else ""))
                else:
                    lines = sorted({v.line for v in hits})
                    failures.append(f"{f}:{lines[0]}: [{rule}] {RULES[rule]} Baseline allows {base[key]}, found {cur[key]}; the new one is among lines {lines}.")
            elif cur[key] < base[key]:
                failures.append(f"{rel}: [{rule}] {f} improved {base[key]} -> {cur[key]}; run scripts/lint/clip_lint.py --update-baseline to lock it in")
        for key, n in base.items():
            if key[0] not in NEVER_BASELINED:
                baselined[key] += n
    if lint_existed:
        old = baselines_at(root, args.against)
        old_rules = set(re.findall(r'^    "([a-z]+/[a-z-]+)":', git_show(root, args.against, LINT_PATH) or "", re.M))
        for (rule, f), n in sorted(baselined.items()):
            if rule in old_rules and n > old[(rule, f)]:
                failures.append(f"{f}: [guard/baseline-growth] FP-4.6: {rule} allowance grew {old[(rule, f)]} -> {n} versus {args.against}. Fix the code; never raise a baseline.")
    scope = change_scope_problem(committed_paths(root, args.against))
    if scope:
        failures.append(f"[{CHANGE_SCOPE}] {RULES[CHANGE_SCOPE]} (the commits since {args.against} touch {scope})")

    for line in failures:
        print(line)
    if failures:
        print(f"clip-lint: {len(failures)} problem(s)", file=sys.stderr)
        return 1
    total = sum(sum(c.values()) for c in current.values())
    print(f"clip-lint: ok ({len(modules)} modules, {total} baselined violations left)")
    return 0


if __name__ == "__main__":
    sys.exit(main())

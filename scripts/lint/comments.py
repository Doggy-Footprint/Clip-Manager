from __future__ import annotations

import ast
import io
import re
import tokenize
from pathlib import PurePosixPath

C_LIKE = {".kt", ".kts", ".cpp", ".h", ".c", ".hpp", ".java"}
HASH = {".sh", ".properties", ".yml", ".yaml", ".toml", ".keep", ".pro", ".cfg", ".ini", ".gitignore", ".worktreeinclude"}
HASH_NAMES = {
    "CMakeLists.txt", ".gitignore", ".worktreeinclude", ".gitattributes", ".editorconfig", "gradlew",
}
BATCH = {".bat", ".cmd"}

SUFFIX_LANG = {
    **{s: "c" for s in C_LIKE},
    **{s: "hash" for s in HASH},
    **{s: "batch" for s in BATCH},
    ".xml": "xml",
    ".py": "py",
    ".md": "md",
}
NAME_LANG = {n: "hash" for n in HASH_NAMES}


def language(path: str) -> str | None:
    p = PurePosixPath(path)
    return SUFFIX_LANG.get(p.suffix) or NAME_LANG.get(p.name)


def spans(text: str, lang: str) -> list[tuple[int, int]]:
    if lang not in SPANS:
        raise ValueError(lang)
    return SPANS[lang](text)


def _xml_spans(text: str) -> list[tuple[int, int]]:
    return [(m.start(), m.end()) for m in re.finditer(r"<!--.*?-->", text, re.S)]


HASH_LINE = re.compile(r"^[ \t]*#[^\r\n]*", re.M)


def _hash_spans(text: str) -> list[tuple[int, int]]:
    out = []
    for m in HASH_LINE.finditer(text):
        if not (m.start() == 0 and text.startswith("#!")):
            out.append((m.start() + len(m.group(0)) - len(m.group(0).lstrip()), m.end()))
    return out


BATCH_LINE = re.compile(r"^[ \t]*(?:@?rem(?=[ \t\r\n]|$)|::)[^\r\n]*", re.M | re.I)


def _batch_spans(text: str) -> list[tuple[int, int]]:
    out = []
    for m in BATCH_LINE.finditer(text):
        out.append((m.start() + len(m.group(0)) - len(m.group(0).lstrip()), m.end()))
    return out


FENCE = re.compile(r"(`{3,}|~{3,})")
TICKS = re.compile(r"`+")


def _md_protected(text: str) -> bytearray:
    mask = bytearray(len(text))
    fence = ""
    pos = 0
    for line in text.split("\n"):
        end = pos + len(line)
        body = line.lstrip(" ")
        marker = FENCE.match(body) if len(line) - len(body) <= 3 else None
        if not fence:
            if marker:
                fence = marker.group(1)
                mask[pos : end + 1] = b"\1" * len(mask[pos : end + 1])
        else:
            mask[pos : end + 1] = b"\1" * len(mask[pos : end + 1])
            closes = (
                marker
                and marker.group(1)[0] == fence[0]
                and len(marker.group(1)) >= len(fence)
                and not body[marker.end() :].strip()
            )
            if closes:
                fence = ""
        pos = end + 1
    runs = [(m.start(), m.end()) for m in TICKS.finditer(text) if not mask[m.start()]]
    i = 0
    while i < len(runs):
        open_at, open_end = runs[i]
        i += 1
        for j in range(i, len(runs)):
            close_at, close_end = runs[j]
            if "\n\n" in text[open_end:close_at]:
                break
            if close_end - close_at == open_end - open_at:
                mask[open_at:close_end] = b"\1" * (close_end - open_at)
                i = j + 1
                break
    return mask


def _md_spans(text: str) -> list[tuple[int, int]]:
    mask = _md_protected(text)
    return [(m.start(), m.end()) for m in re.finditer(r"<!--.*?-->", text, re.S) if not mask[m.start()]]


def _c_spans(text: str) -> list[tuple[int, int]]:
    out: list[tuple[int, int]] = []
    stack: list[list] = [["code", 0]]
    i, n = 0, len(text)
    while i < n:
        mode = stack[-1]
        ch = text[i]
        if mode[0] == "code":
            if text.startswith("//", i):
                end = text.find("\n", i)
                end = n if end < 0 else end
                out.append((i, end))
                i = end
            elif text.startswith("/*", i):
                depth, j = 1, i + 2
                while j < n and depth:
                    if text.startswith("/*", j):
                        depth, j = depth + 1, j + 2
                    elif text.startswith("*/", j):
                        depth, j = depth - 1, j + 2
                    else:
                        j += 1
                out.append((i, j))
                i = j
            elif text.startswith('"""', i):
                stack.append(["raw", 0])
                i += 3
            elif ch == '"':
                stack.append(["str", 0])
                i += 1
            elif ch == "'":
                m = re.match(r"'(\\.|[^\\'\n])[^'\n]{0,5}'", text[i:])
                i += len(m.group(0)) if m else 1
            elif ch == "{":
                mode[1] += 1
                i += 1
            elif ch == "}":
                if mode[1] == 0 and len(stack) > 1:
                    stack.pop()
                else:
                    mode[1] -= 1
                i += 1
            else:
                i += 1
        else:
            if mode[0] == "str" and ch == "\\":
                i += 2
            elif mode[0] == "str" and ch == '"':
                stack.pop()
                i += 1
            elif mode[0] == "raw" and text.startswith('"""', i):
                while text.startswith('""""', i):
                    i += 1
                stack.pop()
                i += 3
            elif text.startswith("${", i):
                stack.append(["code", 0])
                i += 2
            else:
                i += 1
    return out


def _py_spans(text: str) -> list[tuple[int, int]]:
    starts = [0]
    for line in text.splitlines(keepends=True):
        starts.append(starts[-1] + len(line))

    def offset(row: int, col: int) -> int:
        return starts[row - 1] + col

    out = []
    for tok in tokenize.generate_tokens(io.StringIO(text).readline):
        if tok.type == tokenize.COMMENT and not (tok.start == (1, 0) and tok.string.startswith("#!")):
            out.append((offset(*tok.start), offset(*tok.end)))
    for node in ast.walk(ast.parse(text)):
        if isinstance(node, (ast.Module, ast.ClassDef, ast.FunctionDef, ast.AsyncFunctionDef)) and node.body:
            first = node.body[0]
            if isinstance(first, ast.Expr) and isinstance(first.value, ast.Constant) and isinstance(first.value.value, str):
                out.append((offset(first.lineno, first.col_offset), offset(first.end_lineno, first.end_col_offset)))
    return sorted(out)


def blank(text: str, found: list[tuple[int, int]]) -> str:
    chars = list(text)
    for a, b in found:
        for k in range(a, b):
            if chars[k] != "\n":
                chars[k] = " "
    return "".join(chars)


def strip(text: str, found: list[tuple[int, int]]) -> str:
    if not found:
        return text
    blanked = blank(text, found)
    touched = set()
    for a, b in found:
        touched.update(range(text.count("\n", 0, a), text.count("\n", 0, b) + 1))
    old_lines = text.split("\n")
    new_lines = blanked.split("\n")
    out: list[str] = []
    deleted = False
    for idx, (old, new) in enumerate(zip(old_lines, new_lines)):
        if idx in touched and not new.strip():
            if old.strip():
                deleted = True
                continue
        line = new.rstrip() if idx in touched else new
        if not line.strip():
            if deleted and (not out or not out[-1].strip() or out[-1].rstrip().endswith(("{", "(", "["))):
                continue
        elif deleted and out and not out[-1].strip() and line.lstrip().startswith(("}", ")", "]")):
            out.pop()
        if line.strip():
            deleted = False
        out.append(line)
    while out and not out[0].strip() and len(out) > 1:
        out.pop(0)
    return "\n".join(out)


SPANS = {
    "c": _c_spans,
    "xml": _xml_spans,
    "hash": _hash_spans,
    "batch": _batch_spans,
    "md": _md_spans,
    "py": _py_spans,
}

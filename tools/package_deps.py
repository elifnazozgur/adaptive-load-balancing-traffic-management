#!/usr/bin/env python3
"""Package dependency check (Architecture ADR-09, §8.4; SDD §17.1).

Reads the Java sources under src/main/java, builds the graph of dependencies between
packages of com.bil482.loadbalancer from their import statements and same-package-free
fully qualified references, prints it and checks that it has no cycle. Comments and
string, text-block and char literals are ignored.

    python3 tools/package_deps.py            # print the edges, exit 1 on a cycle
    python3 tools/package_deps.py --mermaid  # print the graph as a Mermaid flowchart

Exit codes: 0 no cycle, 1 cycle found (the cycle is printed), 2 usage or input error.
Only the Python standard library is used.
"""

import argparse
import re
import sys
from pathlib import Path

ROOT_PACKAGE = "com.bil482.loadbalancer"
SOURCE_DIR = Path("src/main/java")

PACKAGE_RE = re.compile(r"^\s*package\s+([\w.]+)\s*;", re.MULTILINE)
IMPORT_RE = re.compile(r"^\s*import\s+(?:static\s+)?([\w.]+)(?:\.\*)?\s*;", re.MULTILINE)
# Fully qualified names written in the code, for example in Javadoc {@link} or a cast.
QUALIFIED_RE = re.compile(r"\b(" + re.escape(ROOT_PACKAGE) + r"(?:\.[a-z]\w*)*)\.[A-Z]\w*")
# Comments and string, text-block and char literals, matched in one left-to-right pass so
# that "//" inside a string does not start a comment and a class name inside a string or a
# comment is not taken as a dependency.
NON_CODE_RE = re.compile(
    r'"""(?:\\[\s\S]|(?!""")[^\\])*"""'
    r'|"(?:\\[^\r\n]|[^"\\\r\n])*"'
    r"|'(?:\\[^\r\n]|[^'\\\r\n])*'"
    r'|/\*[\s\S]*?\*/|//[^\r\n]*'
)


def mask_non_code(source):
    """Replaces comments and literals with spaces, keeping line breaks, so tokens stay apart."""
    return NON_CODE_RE.sub(lambda match: re.sub(r"[^\r\n]", " ", match.group()), source)


def short(package):
    """Returns the package name relative to the root package; the root itself is 'app'."""
    if package == ROOT_PACKAGE:
        return "app"
    return package[len(ROOT_PACKAGE) + 1:]


def target_package(name, known):
    """Maps an imported class or member name to the longest known package that contains it."""
    parts = name.split(".")
    for end in range(len(parts), 0, -1):
        candidate = ".".join(parts[:end])
        if candidate in known:
            return candidate
    return None


def build_graph(source_dir):
    files = sorted(source_dir.rglob("*.java"))
    if not files:
        raise ValueError(f"no Java files under {source_dir}")
    sources = {}
    for path in files:
        code = mask_non_code(path.read_text(encoding="utf-8"))
        match = PACKAGE_RE.search(code)
        if match is None:
            raise ValueError(f"no package declaration in {path}")
        sources.setdefault(match.group(1), []).append(code)
    known = {p for p in sources if p == ROOT_PACKAGE or p.startswith(ROOT_PACKAGE + ".")}
    graph = {p: set() for p in known}
    for package in known:
        for code in sources[package]:
            names = IMPORT_RE.findall(code) + [m + ".X" for m in QUALIFIED_RE.findall(code)]
            for name in names:
                target = target_package(name, known)
                if target is not None and target != package:
                    graph[package].add(target)
    return graph


def find_cycle(graph):
    """Returns one cycle as a list of packages (first == last), or None."""
    white, grey, black = 0, 1, 2
    colour = {p: white for p in graph}
    stack = []

    def visit(node):
        colour[node] = grey
        stack.append(node)
        for nxt in sorted(graph[node]):
            if colour[nxt] == grey:
                return stack[stack.index(nxt):] + [nxt]
            if colour[nxt] == white:
                found = visit(nxt)
                if found:
                    return found
        stack.pop()
        colour[node] = black
        return None

    for node in sorted(graph):
        if colour[node] == white:
            found = visit(node)
            if found:
                return found
    return None


def main(argv):
    parser = argparse.ArgumentParser(description="Check that the package graph is acyclic (ADR-09).")
    parser.add_argument("--src", type=Path, default=SOURCE_DIR, help="source root (default: src/main/java)")
    parser.add_argument("--mermaid", action="store_true", help="print the graph as a Mermaid flowchart")
    args = parser.parse_args(argv)
    try:
        graph = build_graph(args.src)
    except (OSError, ValueError) as error:
        print(f"package_deps: {error}", file=sys.stderr)
        return 2

    if args.mermaid:
        print("flowchart TD")
        for package in sorted(graph):
            for target in sorted(graph[package]):
                print(f"    {short(package).replace('.', '_')}[{short(package)}] --> "
                      f"{short(target).replace('.', '_')}[{short(target)}]")
    else:
        for package in sorted(graph):
            targets = ", ".join(short(t) for t in sorted(graph[package])) or "-"
            print(f"{short(package):20} -> {targets}")

    cycle = find_cycle(graph)
    if cycle:
        print("Package cycle found: " + " -> ".join(short(p) for p in cycle), file=sys.stderr)
        return 1
    print(f"OK: {len(graph)} packages, no cycle.", file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))

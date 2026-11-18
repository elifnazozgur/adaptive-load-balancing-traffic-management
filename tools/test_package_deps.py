"""Tests for tools/package_deps.py: python3 -m unittest discover -s tools"""

import tempfile
import unittest
from pathlib import Path

import package_deps


def write(root, package, name, body=""):
    folder = root.joinpath(*package.split("."))
    folder.mkdir(parents=True, exist_ok=True)
    (folder / f"{name}.java").write_text(f"package {package};\n{body}\nclass {name} {{}}\n", encoding="utf-8")


class PackageDepsTest(unittest.TestCase):

    def test_acyclic_graph_passes(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            write(root, "com.bil482.loadbalancer.core", "A")
            write(root, "com.bil482.loadbalancer.server", "B", "import com.bil482.loadbalancer.core.A;")
            self.assertEqual(0, package_deps.main(["--src", tmp]))

    def test_cycle_fails_with_exit_code_1(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            write(root, "com.bil482.loadbalancer.core", "A", "import com.bil482.loadbalancer.server.B;")
            write(root, "com.bil482.loadbalancer.server", "B", "import com.bil482.loadbalancer.core.A;")
            graph = package_deps.build_graph(root)
            self.assertIsNotNone(package_deps.find_cycle(graph))
            self.assertEqual(1, package_deps.main(["--src", tmp]))

    def test_fully_qualified_reference_counts_but_comments_do_not(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            write(root, "com.bil482.loadbalancer.core", "A",
                  "// com.bil482.loadbalancer.server.B in a comment\n/** {@link com.bil482.loadbalancer.server.B} */")
            write(root, "com.bil482.loadbalancer.server", "B",
                  "class Use { com.bil482.loadbalancer.core.A a; }")
            graph = package_deps.build_graph(root)
            self.assertEqual(set(), graph["com.bil482.loadbalancer.core"])
            self.assertEqual({"com.bil482.loadbalancer.core"}, graph["com.bil482.loadbalancer.server"])

    def test_comment_marker_inside_string_does_not_hide_a_reference(self):
        # Review on #116: "//" inside a string must not start a comment, or the cycle
        # alpha -> beta -> alpha passed with exit code 0.
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            write(root, "com.bil482.loadbalancer.alpha", "A",
                  'class UseB { Object f() { return "https://example/" + new com.bil482.loadbalancer.beta.B(); } }')
            write(root, "com.bil482.loadbalancer.beta", "B", "import com.bil482.loadbalancer.alpha.A;")
            graph = package_deps.build_graph(root)
            self.assertEqual({"com.bil482.loadbalancer.beta"}, graph["com.bil482.loadbalancer.alpha"])
            self.assertEqual(1, package_deps.main(["--src", tmp]))

    def test_class_names_inside_literals_are_not_dependencies(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            write(root, "com.bil482.loadbalancer.alpha", "A",
                  'class Names { String s = "com.bil482.loadbalancer.beta.B"; char c = \'"\';\n'
                  '  String t = """\n    import com.bil482.loadbalancer.beta.B;\n    """; }')
            write(root, "com.bil482.loadbalancer.beta", "B", "import com.bil482.loadbalancer.alpha.A;")
            graph = package_deps.build_graph(root)
            self.assertEqual(set(), graph["com.bil482.loadbalancer.alpha"])
            self.assertEqual(0, package_deps.main(["--src", tmp]))

    def test_missing_sources_exit_code_2(self):
        with tempfile.TemporaryDirectory() as tmp:
            self.assertEqual(2, package_deps.main(["--src", tmp]))


if __name__ == "__main__":
    unittest.main()

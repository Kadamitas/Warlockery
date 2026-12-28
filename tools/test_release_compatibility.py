"""Regression checks for release targets and read-only JAR inspection."""
import json
import os
import pathlib
import subprocess
import sys
import tempfile
import textwrap
import unittest
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]


class ReleaseCompatibilityTest(unittest.TestCase):
    def test_default_build_and_publication_target_the_same_release(self):
        feed = json.loads((ROOT / "update.json").read_text())
        game = "26.4.1"
        published = feed["promos"][f"{game}-recommended"]
        self.assertEqual(published, feed["promos"][f"{game}-latest"])
        self.assertIn(published, feed[game])
        # The development build can be newer than the public download.
        patch = ROOT / "patches" / game
        version = (patch / "changelog.txt").read_text().splitlines()[0].removeprefix("Warlockery ")
        self.assertIn(f'VERSION = "{version}"', (patch / "build_patch.py").read_text().splitlines())
        self.assertGreaterEqual(tuple(map(int, version.split("."))), tuple(map(int, published.split("."))))
        release = f"{version}-mc{game}"
        workflows = ROOT / ".github/workflows"
        default = (workflows / "build.yml").read_text()
        self.assertIn(f"name: Build Warlockery {version}", default.splitlines())
        self.assertIn("uses: ./.github/workflows/build-2641.yml", default)
        build = (workflows / "build-2641.yml").read_text()
        self.assertIn(f"patches/{game}/build/release/warlockery*-{release}.jar", build)
        for site in ("curseforge", "modrinth"):
            publish = (workflows / f"publish-{site}.yml").read_text()
            self.assertIn(f"default: v{release}", [line.strip() for line in publish.splitlines()], site)

    def run_inspection(self, metadata, supporter=False):
        workflow = (ROOT / ".github/workflows/publish-curseforge.yml").read_text()
        section = workflow.split("- name: Inspect release Minecraft compatibility", 1)[1]
        source = textwrap.dedent(section.split("python3 - <<'PY'\n", 1)[1].split("\n          PY", 1)[0])
        with tempfile.TemporaryDirectory() as temporary:
            directory = pathlib.Path(temporary)
            (directory / "artifacts").mkdir()
            for index, (name, contents) in enumerate(metadata):
                with zipfile.ZipFile(directory / "artifacts" / f"mod-{index}.jar", "w") as jar:
                    jar.writestr(name, contents)
            output = directory / "environment"
            result = subprocess.run([sys.executable, "-c", source], cwd=directory,
                                    env={**os.environ, "GITHUB_ENV": str(output),
                                         "SUPPORTER_NEOFORGE_ONLY": str(supporter).lower()},
                                    capture_output=True, text=True)
            return result, output.read_text() if output.exists() else ""

    def fabric(self, target):
        return ("fabric.mod.json", json.dumps({"id": "warlockery", "depends": {"minecraft": "~" + target}}))

    def forge(self, target, metadata="META-INF/mods.toml"):
        upper = "26.4" if target == "26.3" else "26.3"
        return (metadata, f'[[dependencies.warlockery]]\nmodId="minecraft"\nversionRange="[{target},{upper})"\n')

    def test_legacy_fabric_target(self):
        result, output = self.run_inspection([self.fabric("26.3")])
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual("MINECRAFT_TARGET=26.3\n", output)

    def test_legacy_forge_and_neoforge_targets(self):
        result, output = self.run_inspection([self.forge("26.3"), self.forge("26.3", "META-INF/neoforge.mods.toml")])
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual("MINECRAFT_TARGET=26.3\n", output)

    def test_exact_2641_targets(self):
        for metadata in ("META-INF/mods.toml", "META-INF/neoforge.mods.toml"):
            with self.subTest(metadata=metadata):
                result, output = self.run_inspection([
                    ("fabric.mod.json", json.dumps({"id": "warlockery", "depends": {"minecraft": "=26.4.1"}})),
                    (metadata, '[[dependencies.warlockery]]\nmodId="minecraft"\nversionRange="[26.4.1]"\n')
                ])
                self.assertEqual(0, result.returncode, result.stderr)
                self.assertEqual("MINECRAFT_TARGET=26.4.1\n", output)

    def test_supporter_stays_on_262(self):
        result, output = self.run_inspection([self.forge("26.2", "META-INF/neoforge.mods.toml")], supporter=True)
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual("MINECRAFT_TARGET=26.2\n", output)

    def test_mixed_targets_are_rejected(self):
        result, output = self.run_inspection([self.fabric("26.3"), self.forge("26.2")])
        self.assertNotEqual(0, result.returncode)
        self.assertEqual("", output)

    def test_supporter_upgrade_is_rejected(self):
        result, output = self.run_inspection([self.fabric("26.3")], supporter=True)
        self.assertNotEqual(0, result.returncode)
        self.assertEqual("", output)

    def test_unsupported_constraint_is_rejected(self):
        result, output = self.run_inspection([self.fabric("26.4")])
        self.assertNotEqual(0, result.returncode)
        self.assertEqual("", output)

    def test_missing_metadata_and_empty_release_are_rejected(self):
        for metadata in ([("unrelated.txt", "")], []):
            with self.subTest(metadata=metadata):
                result, output = self.run_inspection(metadata)
                self.assertNotEqual(0, result.returncode)
                self.assertEqual("", output)


if __name__ == "__main__":
    unittest.main()


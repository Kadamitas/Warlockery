"""Regression checks for the read-only release-JAR compatibility inspection."""
import hashlib
import json
import os
import pathlib
import subprocess
import sys
import tempfile
import textwrap
import unittest
import zipfile

if __package__:
    from . import release_bundles
else:
    import release_bundles

ROOT = pathlib.Path(__file__).resolve().parents[1]


class ReleaseCompatibilityTest(unittest.TestCase):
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

    def test_current_fabric_target(self):
        result, output = self.run_inspection([self.fabric("26.3")])
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual("MINECRAFT_TARGET=26.3\n", output)

    def test_current_forge_and_neoforge_targets(self):
        result, output = self.run_inspection([self.forge("26.3"), self.forge("26.3", "META-INF/neoforge.mods.toml")])
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual("MINECRAFT_TARGET=26.3\n", output)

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


class QuiltPublishingTest(unittest.TestCase):
    platforms = ["curseforge"]

    def test_quilt_selection(self):
        for platform in self.platforms:
            workflow = (ROOT / f".github/workflows/publish-{platform}.yml").read_text()
            step = workflow.split("- name: Select Quilt release asset", 1)[1].split("\n      - name:", 1)[0]
            source = textwrap.dedent(step.split("run: |\n", 1)[1])
            for tag, loader, expected in (("v1.5.6", "all", platform == "curseforge"),
                                          ("v2.0.4", "all", False), ("v2.0.5", "all", True),
                                          ("v2.0.5-beta.1", "all", True), ("v2.0.10", "all", True),
                                          ("v3.0.0", "all", True), ("v2.0.5", "fabric", False),
                                          ("v2.0.5", "quilt", True), ("v2.0.5", "neoforge", False)):
                with self.subTest(platform=platform, tag=tag, loader=loader), tempfile.TemporaryDirectory() as tmp:
                    output = pathlib.Path(tmp) / "environment"
                    subprocess.run([sys.executable, "-c", source], check=True,
                                   env={**os.environ, "GITHUB_ENV": str(output), "RELEASE_TAG": tag,
                                        "REQUESTED_LOADER": loader})
                    self.assertEqual(f"INCLUDE_QUILT={str(expected).lower()}\n", output.read_text())

    def test_quilt_and_fabric_binaries_are_distinct(self):
        for platform in self.platforms:
            workflow = (ROOT / f".github/workflows/publish-{platform}.yml").read_text()
            section = workflow.split("- name: Inspect release Minecraft compatibility", 1)[1]
            source = textwrap.dedent(section.split("python3 - <<'PY'\n", 1)[1].split("\n          PY", 1)[0])
            cases = [
                ("quilt", "2.0.5", "2.0.5", {}, True),
                ("quilt", "2.0.5", "2.0.4", {}, False),
                ("quilt", "2.0.10", "2.0.9", {}, False),
                ("quilt", "2.0.5", "2.0.5", {"quilt_loader": None}, False),
                ("quilt", "2.0.5", "2.0.5", {"fabric-api": None}, False),
                ("quilt", "2.0.5", "2.0.5", {"fabricloader": None}, False),
                ("quilt", "2.0.5", "2.0.5", {"fabric-api": ">=0.161.0+26.2"}, False),
                ("quilt", "2.0.5", "2.0.5", {"minecraft": "~26.2", "fabric-api": ">=0.161.0+26.2"}, False),
                ("quilt", "2.0.5", "2.0.5", {"java": ">=21"}, False),
                ("quilt", "1.5.6", "1.5.6", {"fabricloader": None}, True),
                ("fabric", "2.0.5", "2.0.5", {}, False),
            ]
            for name, release, version, changes, valid in cases:
                with self.subTest(platform=platform, loader=name, release=release, version=version, changes=changes), \
                        tempfile.TemporaryDirectory() as tmp:
                    folder = pathlib.Path(tmp) / "artifacts"
                    folder.mkdir()
                    deps = {"minecraft": "~26.3", "java": ">=25", "fabricloader": ">=0.19.5",
                            "quilt_loader": ">=0.30.2", "fabric-api": ">=0.161.0+26.3", **changes}
                    data = {"id": "warlockery", "version": version,
                            "depends": {key: value for key, value in deps.items() if value is not None}}
                    with zipfile.ZipFile(folder / f"warlockery-{name}-{release}.jar", "w") as jar:
                        jar.writestr("fabric.mod.json", json.dumps(data))
                    output = folder / "environment"
                    result = subprocess.run([sys.executable, "-c", source], cwd=tmp,
                                            env={**os.environ, "GITHUB_ENV": str(output), "RELEASE_TAG": "v" + release,
                                                 "SUPPORTER_NEOFORGE_ONLY": "false"}, capture_output=True, text=True)
                    self.assertEqual(valid, result.returncode == 0, result.stderr)
                    self.assertEqual(valid, output.exists())


class ReleaseBundleTest(unittest.TestCase):
    def test_both_loaders_required_from_205(self):
        for version in ("2.0.4", "2.0.5", "2.0.10", "3.0.0"):
            with self.subTest(version=version), tempfile.TemporaryDirectory() as tmp:
                root = pathlib.Path(tmp)
                loaders = ["fabric"] if version == "2.0.4" else ["fabric", "quilt"]
                self.assertEqual("quilt" in loaders, "quiltReleaseBundle" in release_bundles.tasks(version))
                for loader in loaders:
                    folder = (root if loader == "fabric" else root / "quilt") / version
                    folder.mkdir(parents=True)
                    for suffix in ("", "-sources"):
                        artifact = folder / f"warlockery-{loader}-{version}{suffix}.jar"
                        artifact.write_bytes(artifact.name.encode())
                        digest = hashlib.sha256(artifact.read_bytes()).hexdigest().upper()
                        checksum = artifact.with_suffix(".jar.sha256")
                        checksum.write_text(f"{digest}  {artifact.name}\n")
                    if loader == "fabric" and "quilt" in loaders:
                        with self.assertRaisesRegex(ValueError, "Unexpected bundle"):
                            release_bundles.verify(root, version)
                release_bundles.verify(root, version)
                artifact.write_bytes(b"wrong binary")
                with self.assertRaisesRegex(ValueError, "Checksum mismatch"):
                    release_bundles.verify(root, version)


if __name__ == "__main__":
    unittest.main()

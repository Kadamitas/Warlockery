"""Regression checks for release targets and read-only JAR inspection."""
import json
import os
import pathlib
import re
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
        output = f"patches/{game}/build/verified"
        self.assertIn(f"tests/verify_release.py {output}", build)
        for suffix in (".jar", ".jar.sha256"):
            self.assertIn(f"{output}/warlockery*-{release}{suffix}", build)
        for site in ("curseforge", "modrinth"):
            publish = (workflows / f"publish-{site}.yml").read_text()
            self.assertIn(f"default: v{release}", [line.strip() for line in publish.splitlines()], site)

    def run_inspection(self, metadata, supporter=False, *, site="curseforge", tag="", loader="all"):
        workflow = (ROOT / f".github/workflows/publish-{site}.yml").read_text()
        section = workflow.split("- name: Inspect release Minecraft compatibility", 1)[1]
        source = textwrap.dedent(section.split("python3 - <<'PY'\n", 1)[1].split("\n          PY", 1)[0])
        with tempfile.TemporaryDirectory() as temporary:
            directory = pathlib.Path(temporary)
            (directory / "artifacts").mkdir()
            if not isinstance(metadata, dict):
                metadata = {f"mod-{index}.jar": {name: contents}
                            for index, (name, contents) in enumerate(metadata)}
            for filename, entries in metadata.items():
                with zipfile.ZipFile(directory / "artifacts" / filename, "w") as jar:
                    for name, contents in entries.items():
                        jar.writestr(name, contents)
            output = directory / "environment"
            result = subprocess.run([sys.executable, "-c", source], cwd=directory,
                                    env={**os.environ, "GITHUB_ENV": str(output),
                                         "RELEASE_TAG": tag, "REQUESTED_LOADER": loader,
                                         "SUPPORTER_NEOFORGE_ONLY": str(supporter).lower()},
                                    capture_output=True, text=True)
            return result, output.read_text() if output.exists() else ""

    def packages(self, target):
        # Actual Forge packages obtain the version from the manifest, NeoForge uses a literal.
        version = f"2.0.3-mc{target}"
        jars = {}
        for loader in ("forge", "neoforge"):
            prefix = "warlockery" if loader == "forge" else "warlockery-neoforge"
            path = "META-INF/mods.toml" if loader == "forge" else "META-INF/neoforge.mods.toml"
            mod_version = "${file.jarVersion}" if loader == "forge" else "2.0.3"
            constraint = f"[{target}]"
            if loader == "neoforge" and target in ("26.2", "26.3"):
                constraint = "[26.2,26.3)" if target == "26.2" else "[26.3,26.4)"
            jars[f"{prefix}-{version}.jar"] = {
                path: f'[[mods]]\nmodId="warlockery"\nversion="{mod_version}"\n'
                      f'[[dependencies.warlockery]]\nmodId="minecraft"\nversionRange="{constraint}"\n',
                "META-INF/MANIFEST.MF": "Manifest-Version: 1.0\r\nImplementation-Version: 2.0.3\r\n",
            }
        for loader in (("fabric",) if target == "26.2" else ("fabric", "quilt")):
            depends = {"minecraft": f"={target}"}
            if loader == "quilt":
                depends["quilt_loader"] = ">=0.30.2"
            if loader == "fabric" or target == "26.3":
                depends["fabric-api"] = "*"
            jars[f"warlockery-{loader}-{version}.jar"] = {
                "fabric.mod.json": json.dumps({"id": "warlockery", "version": "2.0.3", "depends": depends})
            }
        return jars

    def test_all_game_and_loader_sets_and_targeted_recovery(self):
        for site in ("modrinth", "curseforge"):
            for game in ("26.2", "26.3", "26.4.1"):
                jars = self.packages(game)
                for loader in ("all", "fabric"):
                    selected = jars if loader == "all" else {k: v for k, v in jars.items() if "-fabric-" in k}
                    with self.subTest(site=site, game=game, loader=loader):
                        result, output = self.run_inspection(selected, site=site, tag=f"v2.0.3-mc{game}", loader=loader)
                        self.assertEqual(0, result.returncode, result.stderr)
                        self.assertEqual(f"MINECRAFT_TARGET={game}\n", output)

    def test_inconsistent_packages_stop_before_upload(self):
        for site in ("modrinth", "curseforge"):
            for issue in ("missing_quilt", "extra_quilt", "mislabelled", "wrong_tag", "wrong_mod_version", "api"):
                game = "26.2" if issue == "extra_quilt" else "26.3"
                jars = self.packages(game)
                quilt = f"warlockery-quilt-2.0.3-mc{game}.jar"
                forge = f"warlockery-2.0.3-mc{game}.jar"
                if issue == "missing_quilt":
                    del jars[quilt]
                elif issue == "extra_quilt":
                    data = json.loads(jars[f"warlockery-fabric-2.0.3-mc{game}.jar"]["fabric.mod.json"])
                    data["depends"]["quilt_loader"] = "*"
                    del data["depends"]["fabric-api"]
                    jars[quilt] = {"fabric.mod.json": json.dumps(data)}
                elif issue == "mislabelled":
                    jars[forge] = jars[f"warlockery-neoforge-2.0.3-mc{game}.jar"]
                elif issue == "wrong_tag":
                    jars = {k.replace("mc26.3", "mc26.4.1"): v for k, v in jars.items()}
                    game = "26.4.1"
                elif issue == "wrong_mod_version":
                    jars[forge]["META-INF/MANIFEST.MF"] = "Implementation-Version: 2.0.2\n"
                elif issue == "api":
                    data = json.loads(jars[quilt]["fabric.mod.json"])
                    del data["depends"]["fabric-api"]
                    jars[quilt]["fabric.mod.json"] = json.dumps(data)
                with self.subTest(site=site, issue=issue):
                    result, output = self.run_inspection(jars, site=site, tag=f"v2.0.3-mc{game}")
                    self.assertNotEqual(0, result.returncode)
                    self.assertEqual("", output)

    def test_modrinth_duplicates_are_scoped_to_game_loader_version_and_hash(self):
        workflow = (ROOT / ".github/workflows/publish-modrinth.yml").read_text()
        # Run the exact offline jq filters from the upload step with a synthetic remote catalog.
        schema = re.search(r"if ! jq --exit-status '([^']+)'", workflow)[1]
        match = re.search(r"'(\[\.\[\] \| select\(\.version_number[^']+)'", workflow)[1]
        entry = {"version_number": "2.0.3", "game_versions": ["26.2"], "loaders": ["forge"],
                 "files": [{"hashes": {"sha512": "abc"}}]}
        for versions, valid in (([entry], True), ([{**entry, "game_versions": None}], False)):
            result = subprocess.run(["jq", "-e", schema], input=json.dumps(versions), text=True, capture_output=True)
            self.assertEqual(result.returncode == 0, valid, result.stderr)
        for game, loader, version, digest, expected in (
            ("26.2", "forge", "2.0.3", "abc", "same"),
            ("26.3", "forge", "2.0.3", "abc", "new"),
            ("26.4.1", "forge", "2.0.3", "abc", "new"),
            ("26.2", "fabric", "2.0.3", "abc", "new"),
            ("26.2", "forge", "2.0.4", "abc", "new"),
            ("26.2", "forge", "2.0.3", "changed", "conflict"),
        ):
            result = subprocess.run(["jq", "-r", "--arg", "minecraft", game, "--arg", "loader", loader,
                                     "--arg", "version", version, "--arg", "sha512", digest, match],
                                    input=json.dumps([entry]), text=True, capture_output=True, check=True)
            self.assertEqual(expected, result.stdout.strip())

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


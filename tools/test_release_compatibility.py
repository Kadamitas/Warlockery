"""Regression checks for the read-only release-JAR compatibility inspection."""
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
    from . import curseforge_release as cf
else:
    import curseforge_release as cf

ROOT = pathlib.Path(__file__).resolve().parents[1]


class ModrinthCompatibilityTest(unittest.TestCase):
    def run_inspection(self, metadata, supporter=False, tag="v1.5.7"):
        workflow = (ROOT / ".github/workflows/publish-modrinth.yml").read_text()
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
                                    env={**os.environ, "GITHUB_ENV": str(output), "RELEASE_TAG": tag,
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

    def test_only_unsuffixed_263_is_eligible_for_modrinth_200(self):
        for game in ("26.1.2", "26.2", "26.3", "26.4.1"):
            with self.subTest(game=game):
                result, output = self.run_inspection([self.fabric(game)], tag="v2.0.0")
                self.assertEqual(result.returncode == 0, game == "26.3")
                self.assertEqual(output, "MINECRAFT_TARGET=26.3\n" if game == "26.3" else "")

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


class CurseForgeCompatibilityTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.directory = pathlib.Path(temp.name) / "artifacts"
        self.directory.mkdir()
        (self.directory / "changelog.md").write_text("First line\nSecond line\n")
        self.versions = [{"name": name} for name in (
            "26.1.2", "26.2", "26.3", "26.4.1", "Forge", "NeoForge", "Fabric", "Quilt", "Java 25", "Client", "Server"
        )]

    def jar(self, asset, version="2.0.0", game=None, loader=None, java=25, runtime=True, api=True):
        loader = loader or asset.loader
        game = game or asset.game
        with zipfile.ZipFile(self.directory / asset.filename, "w") as jar:
            if runtime:
                jar.writestr("com/kadamitas/warlockery/Warlockery.class", b"\xca\xfe\xba\xbe")
            if loader in ("Fabric", "Quilt"):
                deps = {"minecraft": ("~" if game in ("26.2", "26.3") else "=") + game,
                        "java": f">={java}", "fabricloader": ">=0.19.5"}
                if api:
                    deps["fabric-api"] = f">=0.161.0+{game}"
                if loader == "Quilt":
                    deps["quilt_loader"] = ">=0.30.2"
                jar.writestr("fabric.mod.json", json.dumps({"id": "warlockery", "version": version, "depends": deps}))
                return
            target = {"26.2": "[26.2,26.3)", "26.3": "[26.3,26.4)"}.get(game, f"[{game}]")
            if loader == "Forge":
                jar.writestr("META-INF/MANIFEST.MF", f"Implementation-Version: {version}\r\n")
                name = "META-INF/mods.toml"
                mod = 'version="${file.jarVersion}"\nfeatures={java_version="[%s,)"}' % java
                required = "mandatory=true"
                minimum = "[66.0.2,)"
            else:
                name = "META-INF/neoforge.mods.toml"
                mod = f'version="{version}"\n[features.warlockery]\njavaVersion="[{java},)"'
                required = 'type="required"'
                minimum = "[26.2.0.45-beta,26.2.0.46-beta)" if version.endswith(cf.SUPPORTER) else "[26.3.0.7-beta,)"
            jar.writestr(name, f'[[mods]]\nmodId="warlockery"\n{mod}\n'
                         f'[[dependencies.warlockery]]\nmodId="{loader.lower()}"\n{required}\nversionRange="{minimum}"\n'
                         f'[[dependencies.warlockery]]\nmodId="minecraft"\n{required}\nversionRange="{target}"\n')

    def complete_release(self):
        assets = cf.release_files("v2.0.0", "all", False)
        for asset in assets:
            self.jar(asset)
        return assets

    def plan(self, loader="all", tag="v2.0.0", supporter=False, channel="release"):
        return cf.plan(self.directory, tag, loader, supporter, channel, self.versions)

    def test_all_twelve_uploads_have_distinct_binaries_and_exact_tags(self):
        self.complete_release()
        (self.directory / "warlockery-2.0.0-sources.jar").write_bytes(b"never publish")
        uploads = self.plan()
        self.assertEqual(12, len(uploads))
        self.assertEqual(12, len({row["metadata"]["displayName"] for row in uploads}))
        expected = {}
        for game, suffix in (("26.1.2", "-mc26.1.2"), ("26.3", ""), ("26.4.1", "-mc26.4.1")):
            for loader, prefix in (("Forge", ""), ("NeoForge", "-neoforge"), ("Fabric", "-fabric"), ("Quilt", "-quilt")):
                expected[f"warlockery{prefix}-2.0.0{suffix}.jar"] = (game, loader)
        self.assertEqual(expected, {row["file"]: (row["game"], row["loader"]) for row in uploads})
        for row in uploads:
            metadata = row["metadata"]
            self.assertEqual([row["game"], row["loader"], "Client", "Server", "Java 25"], metadata["gameVersionNames"])
            self.assertEqual("First line\nSecond line", metadata["changelog"])
            self.assertIn(row["game"], metadata["displayName"])
            if row["loader"] in ("Fabric", "Quilt"):
                self.assertEqual([{"slug": "fabric-api", "projectID": 306612, "type": "requiredDependency"}],
                                 metadata["relations"]["projects"])
            else:
                self.assertNotIn("relations", metadata)

    def test_manual_filter_still_requires_all_assets_before_upload(self):
        assets = self.complete_release()
        selected = self.plan("quilt")
        self.assertEqual(["Quilt"] * 3, [row["loader"] for row in selected])
        (self.directory / assets[-1].filename).unlink()
        with self.assertRaisesRegex(ValueError, "warlockery-quilt-2.0.0-mc26.4.1.jar"):
            self.plan("forge")

    def test_workflow_commands_never_emit_a_partial_plan(self):
        assets = self.complete_release()
        env = {**os.environ, "RELEASE_TAG": "v2.0.0", "REQUESTED_LOADER": "all",
               "SUPPORTER_NEOFORGE_ONLY": "false", "REQUESTED_RELEASE_TYPE": "", "RELEASE_IS_PRERELEASE": "false"}

        def command(action):
            return subprocess.run([sys.executable, str(ROOT / "tools/curseforge_release.py"), action],
                                  cwd=self.directory.parent, env=env, input=json.dumps(self.versions),
                                  text=True, capture_output=True)

        files = command("files")
        self.assertEqual(files.returncode, 0, files.stderr)
        self.assertEqual(files.stdout.splitlines(), [asset.filename for asset in assets])
        planned = command("plan")
        self.assertEqual(planned.returncode, 0, planned.stderr)
        self.assertEqual(json.loads(planned.stdout), self.plan())
        self.jar(assets[-1], game="26.3")
        rejected = command("plan")
        self.assertNotEqual(rejected.returncode, 0)
        self.assertEqual(rejected.stdout, "")
        self.assertIn(assets[-1].filename, rejected.stderr)

    def test_incorrect_or_source_binaries_block_the_entire_plan(self):
        assets = self.complete_release()
        for asset in assets:
            cases = [{"version": "1.5.7"}, {"java": 21}, {"runtime": False}, {"game": "26.2"},
                     {"loader": {"Forge": "NeoForge", "NeoForge": "Forge", "Fabric": "Quilt", "Quilt": "Fabric"}[asset.loader]}]
            if asset.loader in ("Fabric", "Quilt"):
                cases.append({"api": False})
            for case in cases:
                with self.subTest(asset=asset, case=case):
                    self.jar(asset, **case)
                    with self.assertRaisesRegex(ValueError, asset.filename):
                        self.plan()
            self.jar(asset)

    def test_missing_curseforge_name_fails_closed(self):
        self.complete_release()
        versions = self.versions
        for missing in ("Java 25", "26.4.1", "26.3", "26.1.2", "Quilt", "Fabric", "NeoForge", "Forge"):
            with self.subTest(missing=missing):
                self.versions = [entry for entry in versions if entry["name"] != missing]
                with self.assertRaisesRegex(ValueError, missing):
                    self.plan()

    def test_legacy_release_compatibility(self):
        for version, target, count in (("1.5.5", "26.2", 3), ("1.5.6", "26.3", 4), ("1.5.7", "26.2", 3)):
            tag = "v" + version
            assets = cf.release_files(tag, "all", False)
            for asset in assets:
                self.jar(asset, version, target)
            uploads = self.plan(tag=tag)
            self.assertEqual(count, len(uploads))
            self.assertTrue(all(row["game"] == target for row in uploads))
            self.jar(assets[0], version, "26.2" if target == "26.3" else "26.3")
            with self.assertRaisesRegex(ValueError, "different Minecraft"):
                self.plan(tag=tag)

    def test_supporter_requires_neoforge_262_beta(self):
        version = "1.5.7-LlaGuiT0-26.2.0.45"
        tag = "v" + version
        asset, = cf.release_files(tag, "neoforge", True)
        self.jar(asset, version, "26.2")
        valid, = self.plan("neoforge", tag, True, "beta")
        self.assertEqual(("26.2", "NeoForge", "beta"), (valid["game"], valid["loader"], valid["metadata"]["releaseType"]))
        with self.assertRaises(ValueError):
            self.plan("all", tag, True, "beta")
        with self.assertRaises(ValueError):
            self.plan("neoforge", tag, True, "release")
        self.jar(asset, version, "26.3")
        with self.assertRaises(ValueError):
            self.plan("neoforge", tag, True, "beta")


if __name__ == "__main__":
    unittest.main()

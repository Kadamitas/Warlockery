"""Regression checks for release targets and read-only JAR inspection."""
import hashlib
import io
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
from types import SimpleNamespace
from unittest.mock import patch

if __package__:
    from . import dual_release as dual
else:
    import dual_release as dual

ROOT = pathlib.Path(__file__).resolve().parents[1]


class ReleaseCompatibilityTest(unittest.TestCase):
    def test_historical_patch_build(self):
        game = "26.4.1"
        patch_dir = ROOT / "patches" / game
        version = (patch_dir / "changelog.txt").read_text().splitlines()[0].removeprefix("Warlockery ")
        self.assertIn(f'VERSION = "{version}"', (patch_dir / "build_patch.py").read_text().splitlines())
        release = f"{version}-mc{game}"
        build = (ROOT / ".github/workflows/build-2641.yml").read_text()
        output = f"patches/{game}/build/verified"
        self.assertIn(f"tests/verify_release.py {output}", build)
        for suffix in (".jar", ".jar.sha256"):
            self.assertIn(f"{output}/warlockery*-{release}{suffix}", build)

    def test_publication_defaults_follow_the_dual_release_feed(self):
        feed = json.loads((ROOT / "update.json").read_text(encoding="utf-8-sig"))
        version = feed["promos"]["26.3-recommended"]
        for game in dual.GAMES:
            self.assertEqual(version, feed["promos"][f"{game}-recommended"])
            self.assertEqual(version, feed["promos"][f"{game}-latest"])
            self.assertIn(version, feed[game])
        for site in ("curseforge", "modrinth"):
            publish = (ROOT / f".github/workflows/publish-{site}.yml").read_text()
            self.assertIn(f"default: v{version}", [line.strip() for line in publish.splitlines()])
            self.assertIn("needs: [prepare, publish-263]", publish)
            self.assertIn("needs.publish-263.result == 'success'", publish)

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



class DualReleaseTest(unittest.TestCase):
    tag = "v2.1.0"

    def setUp(self):
        workspace = tempfile.TemporaryDirectory()
        self.addCleanup(workspace.cleanup)
        self.path = pathlib.Path(workspace.name)
        for game, loader, stem in dual.targets(self.tag):
            self.write(stem + ".jar", self.binary(game, loader))
            self.write(stem + "-sources.jar", {"com/kadamitas/warlockery/Warlockery.java": ""})

    def write(self, filename, contents):
        target = self.path / filename
        with zipfile.ZipFile(target, "w") as jar:
            for name, value in contents.items():
                jar.writestr(name, value)
        digest = hashlib.sha256(target.read_bytes()).hexdigest()
        (self.path / (filename + ".sha256")).write_text(f"{digest}  {filename}\n")

    def binary(self, game, loader):
        files = {"com/kadamitas/warlockery/Warlockery.class": "fixture"}
        if loader in ("Forge", "NeoForge"):
            forge = loader == "Forge"
            path = "META-INF/mods.toml" if forge else "META-INF/neoforge.mods.toml"
            version = "${file.jarVersion}" if forge else "2.1.0"
            constraint = "[26.3,26.4)" if game == "26.3" else "[26.4.1]"
            java = "[mods.features]\njava_version" if forge else "[features.warlockery]\njavaVersion"
            files[path] = (f'[[mods]]\nmodId="warlockery"\nversion="{version}"\n{java}="[25,)"\n'
                           f'[[dependencies.warlockery]]\nmodId="{loader.lower()}"\nversionRange="*"\nmandatory=true\n'
                           f'[[dependencies.warlockery]]\nmodId="minecraft"\nversionRange="{constraint}"\nmandatory=true\n')
            files["META-INF/MANIFEST.MF"] = "Implementation-Version: 2.1.0\n"
        else:
            deps = {"fabricloader": ">=0.19.5", "java": ">=25",
                    "minecraft": "~26.3" if game == "26.3" else "=26.4.1"}
            data = {"id": "warlockery", "version": "2.1.0", "depends": deps}
            if loader == "Quilt":
                deps["quilt_loader"] = ">=0.30.2"
            if loader == "Fabric" or game == "26.3":
                deps["fabric-api"] = ">=0.1+" + game
            else:
                file = "META-INF/jars/fabric-api-base.jar"
                deps["fabric-api-base"] = "*"
                data["jars"] = [{"file": file}]
                raw = io.BytesIO()
                with zipfile.ZipFile(raw, "w") as nested:
                    nested.writestr("fabric.mod.json", '{"id":"fabric-api-base"}')
                files[file] = raw.getvalue()
                files["META-INF/NOTICE-Quilt.txt"] = "notice"
            files["fabric.mod.json"] = json.dumps(data)
        return files

    def test_exact_assets_and_target_recovery(self):
        names = {f"warlockery{prefix}-2.1.0-mc{game}{suffix}.jar{checksum}"
                 for prefix in ("", "-neoforge", "-fabric", "-quilt")
                 for game in ("26.3", "26.4.1")
                 for suffix in ("", "-sources") for checksum in ("", ".sha256")}
        self.assertEqual(dual.filenames(self.tag), names)
        rows = dual.inspect_release(self.path, self.tag)
        self.assertEqual([r["game"] for r in rows], ["26.3"] * 4 + ["26.4.1"] * 4)
        for row in rows:
            selected = dual.inspect_release(self.path, self.tag, row["game"], row["loader"].lower())
            self.assertEqual([row], selected)
        for tag in ("v2.1.0-LlaGuiT0-26.2.0.45", "v2.0.4", "v2.0.3-mc26.4.1", "v2.1.0-mc26.3"):
            with self.assertRaises(ValueError):
                dual.filenames(tag)

    def test_bad_or_missing_assets_fail_before_even_a_targeted_upload(self):
        quilt = "warlockery-quilt-2.1.0-mc26.4.1.jar"
        for game, loader in (("26.3", "Quilt"), ("26.4.1", "Fabric"), ("26.4.1", "Forge")):
            self.write(quilt, self.binary(game, loader))
            with self.assertRaises(ValueError):
                dual.inspect_release(self.path, self.tag, "26.3", "forge")
        contents = self.binary("26.4.1", "Quilt")
        del contents["META-INF/NOTICE-Quilt.txt"]
        self.write(quilt, contents)
        with self.assertRaises(ValueError):
            dual.inspect_release(self.path, self.tag)
        self.write(quilt, self.binary("26.4.1", "Quilt"))
        sha = self.path / "warlockery-2.1.0-mc26.3-sources.jar.sha256"
        sha.write_text("bad")
        with self.assertRaises(ValueError):
            dual.inspect_release(self.path, self.tag)
        sha.unlink()
        with self.assertRaises(ValueError):
            dual.inspect_release(self.path, self.tag)

    def test_dependencies_and_remote_versions(self):
        names = {v.lower(): v for v in (*dual.GAMES, *dual.LOADERS, "Java 25")}
        for row in dual.inspect_release(self.path, self.tag):
            game, loader = row["game"], row["loader"]
            api = (game, loader) in {("26.3", "Fabric"), ("26.3", "Quilt"), ("26.4.1", "Fabric")}
            cf = dual.metadata(row, "2.1.0", "release", "curseforge", "project", names)
            mr = dual.metadata(row, "2.1.0", "release", "modrinth", "project")
            self.assertEqual("relations" in cf, api)
            self.assertEqual(bool(mr["dependencies"]), api)
            self.assertEqual([game, loader, "Java 25"], cf["gameVersionNames"])
            self.assertEqual([game], mr["game_versions"])
            self.assertEqual([loader.lower()], mr["loaders"])
            self.assertEqual(mr["version_number"], "2.1.0")
            existing = [{**mr, "files": [{"hashes": {"sha512": row["sha512"]}}]}]
            self.assertTrue(dual.modrinth_exists(existing, "2.1.0", row))
            self.assertFalse(dual.modrinth_exists(existing, "2.0.4", row))
            with self.assertRaises(ValueError):
                dual.modrinth_exists(existing, "2.1.0", {**row, "sha512": "different"})

    def test_phases_and_partial_curseforge_recovery(self):
        files = {name: i for i, name in enumerate(sorted(dual.filenames(self.tag)), 1)}
        release = {"created_at": "2027-01-01", "prerelease": False}
        args = SimpleNamespace(tag=self.tag, platform="curseforge", directory=self.path, game="all", loader="all")
        catalog = self.path / "catalog.json"
        catalog.write_text(json.dumps([{"name": v} for v in (*dual.LOADERS, *dual.GAMES)]))
        output = self.path / "output"
        env = {"GITHUB_OUTPUT": str(output), "GITHUB_EVENT_NAME": "release", "GITHUB_RUN_ATTEMPT": "1",
               "PROJECT_ID": "project", "SUPPORTER_NEOFORGE_ONLY": "false", "REQUESTED_RELEASE_TYPE": ""}
        completed = set()
        with patch.dict(os.environ, env), patch.object(dual, "download_release", return_value=(release, files)), \
                patch.object(dual, "prior_curseforge_uploads", return_value=completed):
            dual.prepare(args)
            first, second = [json.loads(line.partition("=")[2])["include"] for line in output.read_text().splitlines()]
            self.assertEqual([r["game"] for r in first], ["26.3"] * 4)
            self.assertEqual([r["game"] for r in second], ["26.4.1"] * 4)
            output.write_text("")
            os.environ["GITHUB_EVENT_NAME"] = "workflow_dispatch"
            args.game, args.loader = "26.4.1", "quilt"
            with self.assertRaises(ValueError):
                dual.prepare(args)
            completed.update(r["file"] for r in first)
            dual.prepare(args)
            self.assertEqual([second[-1]], json.loads(output.read_text().partition("=")[2])["include"])

if __name__ == "__main__":
    unittest.main()

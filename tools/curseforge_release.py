"""Build a read-only CurseForge upload plan from GitHub release binaries."""

import json
import os
from pathlib import Path
import re
import sys
import tomllib
from typing import NamedTuple
import zipfile


LOADERS = ("Forge", "NeoForge", "Fabric", "Quilt")
GAMES = ("26.1.2", "26.3", "26.4.1")
SUPPORTER = "-LlaGuiT0-26.2.0.45"
FABRIC_GAMES = {"~26.2": "26.2", "~26.3": "26.3", "=26.1.2": "26.1.2", "=26.4.1": "26.4.1"}
FML_GAMES = {"[26.2,26.3)": "26.2", "[26.3,26.4)": "26.3", "[26.1.2]": "26.1.2", "[26.4.1]": "26.4.1"}
METADATA = {
    "Forge": "META-INF/mods.toml",
    "NeoForge": "META-INF/neoforge.mods.toml",
    "Fabric": "fabric.mod.json",
    "Quilt": "fabric.mod.json",
}


class Artifact(NamedTuple):
    filename: str
    loader: str
    game: str | None


def release_files(tag, requested, supporter):
    if not re.fullmatch(r"v\d+\.\d+\.\d+[-.\w+]*", tag):
        raise ValueError("Invalid release tag")
    if requested not in ("all", "forge", "neoforge", "fabric", "quilt"):
        raise ValueError("Unknown loader selection")
    if supporter != tag.endswith(SUPPORTER) or (supporter and requested != "neoforge"):
        raise ValueError("Supporter releases require a matching NeoForge-only tag")

    # Verify the complete 2.0.0 release even on a manual single-loader retry.
    if tag == "v2.0.0":
        loaders, games = LOADERS, GAMES
    else:
        games = (None,)
        loaders = LOADERS if tag == "v1.5.6" else LOADERS[:3]
        if requested != "all":
            loaders = [name for name in LOADERS if name.lower() == requested]

    files = []
    for game in games:
        suffix = "" if game in (None, "26.3") else f"-mc{game}"
        for loader in loaders:
            prefix = "warlockery" if loader == "Forge" else f"warlockery-{loader.lower()}"
            files.append(Artifact(f"{prefix}-{tag[1:]}{suffix}.jar", loader, game))
    return files


def fabric_game(data, loader, version):
    deps = data.get("depends", {})
    if data.get("id") != "warlockery" or data.get("version") != version:
        raise ValueError("Unexpected Fabric mod ID or version")
    if not deps.get("fabricloader") or not deps.get("fabric-api"):
        raise ValueError("Missing Fabric Loader or Fabric API dependency")
    if bool(deps.get("quilt_loader")) != (loader == "Quilt"):
        raise ValueError("Quilt Loader dependency does not match the artifact")
    game = FABRIC_GAMES.get(deps.get("minecraft"))
    if version == "2.0.0":
        if deps.get("java") != ">=25":
            raise ValueError("Expected Java 25")
        if not deps["fabric-api"].endswith(f"+{game}"):
            raise ValueError("Fabric API targets another game")
    return game


def fml_game(jar, data, loader, version):
    mods = data.get("mods", [])
    if len(mods) != 1 or mods[0].get("modId") != "warlockery":
        raise ValueError("Unexpected FML mod ID")
    actual = mods[0].get("version")
    if actual == "${file.jarVersion}":
        manifest = jar.read("META-INF/MANIFEST.MF").decode().splitlines()
        if f"Implementation-Version: {version}" not in manifest:
            raise ValueError("Unexpected JAR manifest version")
    elif actual != version:
        raise ValueError("Unexpected FML mod version")
    deps = data.get("dependencies", {}).get("warlockery", [])
    required = {dep["modId"]: dep.get("versionRange") for dep in deps
                if dep.get("mandatory") is True or dep.get("type") == "required"}
    if not required.get(loader.lower()):
        raise ValueError(f"Missing {loader} dependency")
    if version.endswith(SUPPORTER) and required["neoforge"] != "[26.2.0.45-beta,26.2.0.46-beta)":
        raise ValueError("Unexpected supporter NeoForge range")
    if version == "2.0.0":
        java = (mods[0].get("features", {}).get("java_version") if loader == "Forge"
                else data.get("features", {}).get("warlockery", {}).get("javaVersion"))
        if java != "[25,)":
            raise ValueError("Expected Java 25")
    return FML_GAMES.get(required.get("minecraft"))


def inspect_jar(path, artifact, version):
    with zipfile.ZipFile(path) as jar:
        expected = METADATA[artifact.loader]
        names = [item for item in jar.namelist() if item in METADATA.values()]
        if names != [expected]:
            raise ValueError(f"Expected only {expected} as mod metadata")
        if "com/kadamitas/warlockery/Warlockery.class" not in jar.namelist():
            raise ValueError("Missing Warlockery runtime class")
        raw = jar.read(expected).decode()
        if expected == "fabric.mod.json":
            game = fabric_game(json.loads(raw), artifact.loader, version)
        else:
            game = fml_game(jar, tomllib.loads(raw), artifact.loader, version)
    if artifact.game is not None:
        if game != artifact.game:
            raise ValueError(f"Expected Minecraft {artifact.game}, found {game}")
    elif game not in ("26.2", "26.3") or (version.endswith(SUPPORTER) and game != "26.2"):
        raise ValueError(f"Unsupported legacy game {game}")
    return game


def plan(directory, tag, requested, supporter, channel, versions):
    if channel not in ("release", "beta", "alpha") or (supporter and channel != "beta"):
        raise ValueError("Invalid release channel")
    changelog = (directory / "changelog.md").read_text(encoding="utf-8").strip()
    if not changelog:
        raise ValueError("Missing release changelog")
    names = {entry["name"].lower(): entry["name"] for entry in versions}
    version = tag[1:]
    uploads = []
    games = set()
    for artifact in release_files(tag, requested, supporter):
        try:
            game = inspect_jar(directory / artifact.filename, artifact, version)
        except (KeyError, OSError, ValueError, zipfile.BadZipFile) as error:
            raise ValueError(f"{artifact.filename}: {error}") from error
        games.add(game)
        loader = artifact.loader
        for key in (game, loader, "Java 25"):
            if key.lower() not in names:
                raise ValueError(f"CurseForge does not list {key}")
        if requested not in ("all", loader.lower()):
            continue
        title = f"Warlockery {version} for {loader}"
        if artifact.game:
            title += f" (Minecraft {game})"
        metadata = {
            "displayName": title,
            "changelog": changelog,
            "changelogType": "markdown",
            "releaseType": channel,
            "gameVersionNames": [names[key] for key in (game, loader.lower(), "client", "server", "java 25")
                                 if key in names],
        }
        if loader in ("Fabric", "Quilt"):
            metadata["relations"] = {"projects": [
                {"slug": "fabric-api", "projectID": 306612, "type": "requiredDependency"}
            ]}
        uploads.append({"file": artifact.filename, "loader": loader, "game": game, "metadata": metadata})
    if tag != "v2.0.0" and len(games) != 1:
        raise ValueError("Legacy release JARs target different Minecraft versions")
    return uploads


def main():
    tag = os.environ["RELEASE_TAG"]
    requested = os.environ["REQUESTED_LOADER"]
    supporter = os.environ["SUPPORTER_NEOFORGE_ONLY"] == "true"
    if sys.argv[1:] == ["files"]:
        for artifact in release_files(tag, requested, supporter):
            print(artifact.filename)
    elif sys.argv[1:] == ["plan"]:
        channel = os.environ["REQUESTED_RELEASE_TYPE"]
        if not channel:
            prerelease = os.environ.get("RELEASE_IS_PRERELEASE") == "true"
            channel = "beta" if prerelease or "beta" in tag.lower() else "release"
            if "alpha" in tag.lower():
                channel = "alpha"
        json.dump(plan(Path("artifacts"), tag, requested, supporter, channel, json.load(sys.stdin)), sys.stdout)
    else:
        raise SystemExit("Expected files or plan")


if __name__ == "__main__":
    try:
        main()
    except ValueError as error:
        raise SystemExit(str(error))

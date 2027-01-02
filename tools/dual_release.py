"""Plan a complete 2.1 release. Only the publishing workflows can upload files.

For a local, offline check: python3 tools/dual_release.py dry-run v2.1.0 PATH
PATH contains eight loader JARs, their sources, and all sixteen SHA-256 files.
"""

import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import io
import json
import os
from pathlib import Path
import re
import subprocess
import tomllib
from urllib.parse import urlencode
import zipfile


GAMES = ("26.3", "26.4.1")
LOADERS = ("Forge", "NeoForge", "Fabric", "Quilt")
CURSE_API = {"slug": "fabric-api", "projectID": 306612, "type": "requiredDependency"}
MODRINTH_API = {"project_id": "P7dR8mSH", "dependency_type": "required"}


def targets(tag):
    if not re.fullmatch(r"v2\.1\.[0-9]+", tag):
        raise ValueError("Expected a regular v2.1.x tag")
    for game in GAMES:
        for loader in LOADERS:
            prefix = "warlockery" if loader == "Forge" else "warlockery-" + loader.lower()
            yield game, loader, f"{prefix}-{tag[1:]}-mc{game}"


def filenames(tag):
    return {stem + ext + digest for _, _, stem in targets(tag)
            for ext in (".jar", "-sources.jar") for digest in ("", ".sha256")}


def check(condition, message):
    if not condition:
        raise ValueError(message)


def inspect_fabric(jar, version, game, loader):
    data = json.loads(jar.read("fabric.mod.json"))
    deps = data["depends"]
    check(data["id"] == "warlockery" and data["version"] == version, "Wrong mod ID or version")
    check(deps["java"] == ">=25" and deps["fabricloader"], "Missing Java or Fabric Loader constraint")
    check(deps["minecraft"] in (("~26.3", "=26.3") if game == "26.3" else ("=26.4.1",)),
          "Incorrect Minecraft constraint")
    check(("quilt_loader" in deps) == (loader == "Quilt"), "Fabric/Quilt mismatch")
    if loader == "Quilt":
        check(deps["quilt_loader"] == ">=0.30.2", "Unexpected Quilt Loader constraint")
    if loader == "Fabric" or game == "26.3":
        check(deps["fabric-api"].endswith("+" + game), "Wrong Fabric API target")
        return
    check("fabric-api" not in deps and jar.getinfo("META-INF/NOTICE-Quilt.txt").file_size,
          "Quilt 26.4.1 must bundle its API modules with notices")
    modules = set()
    for entry in data["jars"]:
        with zipfile.ZipFile(io.BytesIO(jar.read(entry["file"]))) as nested:
            modules.add(json.loads(nested.read("fabric.mod.json"))["id"])
    required = {key for key in deps if key.startswith("fabric-")}
    check("fabric-api-base" in required and required <= modules, "Incomplete bundled Quilt modules")


def inspect_fml(jar, path, version, game, loader):
    data = tomllib.loads(jar.read(path).decode())
    mod, = data["mods"]
    check(mod["modId"] == "warlockery", "Wrong FML mod ID")
    if mod["version"] == "${file.jarVersion}":
        check("Implementation-Version: " + version in jar.read("META-INF/MANIFEST.MF").decode().splitlines(),
              "Wrong manifest version")
    else:
        check(mod["version"] == version, "Wrong FML version")
    java = (mod["features"]["java_version"] if loader == "Forge"
            else data["features"]["warlockery"]["javaVersion"])
    required = {dep["modId"]: dep["versionRange"] for dep in data["dependencies"]["warlockery"]
                if dep.get("mandatory") is True or dep.get("type") == "required"}
    check(java == "[25,)" and required.get(loader.lower()), "Missing loader or Java constraint")
    check(required["minecraft"] in (("[26.3,26.4)", "[26.3]") if game == "26.3" else ("[26.4.1]",)),
          "Incorrect Minecraft range")


def inspect_binary(path, version, game, loader):
    paths = {"Forge": "META-INF/mods.toml", "NeoForge": "META-INF/neoforge.mods.toml"}
    metadata = paths.get(loader, "fabric.mod.json")
    with zipfile.ZipFile(path) as jar:
        descriptors = [part for part in jar.namelist()
                       if part in (*paths.values(), "fabric.mod.json", "quilt.mod.json")]
        check(descriptors == [metadata], "Mismatched loader descriptors")
        check("com/kadamitas/warlockery/Warlockery.class" in jar.namelist(), "Missing runtime class")
        if loader in paths:
            inspect_fml(jar, metadata, version, game, loader)
        else:
            inspect_fabric(jar, version, game, loader)


def verified_bytes(path):
    checksum = path.with_name(path.name + ".sha256").read_text(encoding="utf-8-sig").strip()
    parts = checksum.split()
    data = path.read_bytes()
    check(parts and parts[0].lower() == hashlib.sha256(data).hexdigest(), f"{path.name}: checksum mismatch")
    check(len(parts) == 1 or (len(parts) == 2 and parts[1].removeprefix("*") == path.name),
          f"{path.name}: wrong checksum filename")
    return data


def inspect_release(directory, tag, selected_game="all", selected_loader="all"):
    """Check every file before narrowing the plan to a targeted repair."""
    expected = filenames(tag)
    actual = {f.name for f in directory.iterdir() if f.name.endswith((".jar", ".sha256"))}
    check(expected == actual, f"Unexpected or missing assets: {sorted(actual ^ expected)}")
    selected = []
    for game, loader, stem in targets(tag):
        binary = directory / (stem + ".jar")
        source = directory / (stem + "-sources.jar")
        try:
            data = verified_bytes(binary)
            inspect_binary(binary, tag[1:], game, loader)
            verified_bytes(source)
            with zipfile.ZipFile(source) as jar:
                check("com/kadamitas/warlockery/Warlockery.java" in jar.namelist(), "Missing source code")
        except (ValueError, KeyError, OSError, zipfile.BadZipFile) as error:
            raise ValueError(f"{stem}: {error}") from error
        if selected_game in ("all", game) and selected_loader in ("all", loader.lower()):
            selected.append({"game": game, "loader": loader, "file": binary.name,
                             "sha256": hashlib.sha256(data).hexdigest(),
                             "sha512": hashlib.sha512(data).hexdigest()})
    check(selected, "Unsupported Minecraft or loader selection")
    return selected


def metadata(row, version, channel, platform, project, names=None):
    game, loader = row["game"], row["loader"]
    title = f"Warlockery {version} for {loader} (Minecraft {game})"
    api = loader == "Fabric" or (loader == "Quilt" and game == "26.3")
    if platform == "curseforge":
        tags = [names[game], names[loader.lower()]]
        tags.extend(names[key] for key in ("client", "server", "java 25") if key in names)
        result = {"displayName": title, "changelogType": "markdown", "releaseType": channel,
                  "gameVersionNames": tags}
        if api:
            result["relations"] = {"projects": [CURSE_API]}
        return result
    return {"name": title, "version_number": version, "version_type": channel, "featured": True,
            "status": "listed", "project_id": project, "environment": "client_and_server",
            "file_parts": ["file"], "primary_file": "file", "loaders": [loader.lower()],
            "game_versions": [game], "dependencies": [MODRINTH_API] if api else []}


def modrinth_exists(versions, version, row):
    check(isinstance(versions, list), "Invalid Modrinth catalog")
    found = False
    for entry in versions:
        check(isinstance(entry["version_number"], str) and
              all(isinstance(entry[key], list) and all(isinstance(v, str) for v in entry[key])
                  for key in ("loaders", "game_versions")), "Invalid Modrinth version")
        if (entry["version_number"] == version and row["game"] in entry["game_versions"]
                and row["loader"].lower() in entry["loaders"]):
            check(any(f["hashes"]["sha512"] == row["sha512"] for f in entry["files"]),
                  f"Conflicting Modrinth version for {row['file']}")
            found = True
    return found


def github(endpoint, *, pages=False, output=None):
    command = ["gh", "api", f"repos/{os.environ['GITHUB_REPOSITORY']}/{endpoint}"]
    if pages:
        command += ["--paginate", "--slurp"]
    if output:
        with output.open("wb") as stream:
            subprocess.run([*command, "-H", "Accept: application/octet-stream"], stdout=stream, check=True)
    else:
        return json.loads(subprocess.check_output(command))


def download_release(tag, directory):
    expected = filenames(tag)
    release = github("releases/tags/" + tag)
    check(release["tag_name"] == tag and not release["draft"] and release["body"].strip(),
          "Expected a published release with notes")
    assets = {a["name"]: a["id"] for a in release["assets"] if a["state"] == "uploaded" and a["size"] > 0}
    check(assets.keys() == expected and len(release["assets"]) == len(expected),
          f"Incomplete or unexpected release assets: {sorted(assets.keys() ^ expected)}")
    directory.mkdir(exist_ok=True)

    def download(file):
        github(f"releases/assets/{int(assets[file])}", output=directory / file)

    with ThreadPoolExecutor(max_workers=4) as workers:
        list(workers.map(download, sorted(expected)))
    return release, assets


def prior_curseforge_uploads(tag, created):
    # The upload API cannot list files. Per-file jobs record successful uploads
    # across manual recoveries, even if a different row in that run failed.
    query = urlencode({"per_page": 100, "created": ">=" + created})
    pages = github("actions/workflows/publish-curseforge.yml/runs?" + query, pages=True)
    names = set()
    for page in pages:
        for run in page["workflow_runs"]:
            if run["display_title"] != f"CurseForge {tag}" or str(run["id"]) == os.environ["GITHUB_RUN_ID"]:
                continue
            for jobs in github(f"actions/runs/{int(run['id'])}/jobs?per_page=100", pages=True):
                names.update(job["name"] for job in jobs["jobs"] if job["conclusion"] == "success")
    return names


def prepare(args):
    check(os.environ["SUPPORTER_NEOFORGE_ONLY"] != "true", "Supporter mode requires a supporter tag")
    platform, project = args.platform, os.environ["PROJECT_ID"]
    check(project, "Missing project ID")
    release, assets = download_release(args.tag, args.directory)
    rows = inspect_release(args.directory, args.tag)
    channel = os.environ.get("REQUESTED_RELEASE_TYPE") or ("beta" if release["prerelease"] else "release")
    check(channel in ("release", "alpha", "beta"), "Invalid release channel")
    version = args.tag[1:]
    catalog = json.loads((args.directory / "catalog.json").read_bytes())
    names = None
    if platform == "curseforge":
        names = {x["name"].lower(): x["name"] for x in catalog}
        completed = prior_curseforge_uploads(args.tag, release["created_at"])
        if os.environ["GITHUB_EVENT_NAME"] == "workflow_dispatch":
            check(args.game != "all" and args.loader != "all",
                  "Check CurseForge and select the single missing game and loader")
        check(os.environ["GITHUB_RUN_ATTEMPT"] == "1", "Use a targeted dispatch for a missing CurseForge file")
    batches = {game: [] for game in GAMES}
    for row in rows:
        if platform == "modrinth":
            skip = modrinth_exists(catalog, version, row)
        else:
            skip = row["file"] in completed
        if skip:
            print("Already published:", row["file"])
            continue
        if args.game not in ("all", row["game"]) or args.loader not in ("all", row["loader"].lower()):
            if row["game"] == "26.3" and args.game in ("all", "26.4.1"):
                raise ValueError("Finish the 26.3 uploads before dispatching 26.4.1")
            continue
        row["asset_id"] = int(assets[row["file"]])
        row["metadata"] = metadata(row, version, channel, platform, project, names)
        batches[row["game"]].append(row)
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
        for game, batch in batches.items():
            if batch:
                key = "batch_" + game.replace(".", "")
                print(key + "=" + json.dumps({"include": batch}, separators=(",", ":")), file=output)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("platform", choices=("dry-run", "curseforge", "modrinth"))
    parser.add_argument("tag")
    parser.add_argument("directory", type=Path)
    parser.add_argument("--game", default="all", choices=("all", *GAMES))
    parser.add_argument("--loader", default="all", choices=("all", *(v.lower() for v in LOADERS)))
    args = parser.parse_args()
    if args.platform == "dry-run":
        for row in inspect_release(args.directory, args.tag, args.game, args.loader):
            print(row["game"], row["loader"], row["file"], row["sha256"])
    else:
        prepare(args)


if __name__ == "__main__":
    main()

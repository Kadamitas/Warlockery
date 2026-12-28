"""Rebuild the 26.4.1 hotfix from the three public, digest-pinned Warlockery 2.0.0 releases."""
import argparse
from collections import defaultdict
from concurrent.futures import ThreadPoolExecutor
import hashlib
import io
import json
import os
from pathlib import Path
import shutil
import subprocess
from tempfile import TemporaryDirectory
import zipfile

ROOT = Path(__file__).resolve().parent
VERSION = "2.0.2"
MC = "26.4.1"
NEO = "26.4.1.5-beta"
QUILT_MODULES = set(json.loads((ROOT / "quilt-modules.json").read_text()))
NOTICE = """Contains selected modules from Fabric API 0.170.1+26.4.1 by FabricMC.
Source: https://github.com/FabricMC/fabric
License: Apache-2.0. Each module retains its license and attribution.
Warlockery modified only the module metadata to target Quilt Loader 0.30.2
and its Fabric Loader 0.19.5 compatibility layer. The class files are unchanged.
"""


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def fetch(cache, dep):
    target = cache / dep["url"].rsplit("/", 1)[1]
    if not target.is_file():
        temporary = target.with_suffix(".part")
        subprocess.run(["curl", "-fsSL", "--retry", "3", "-o", str(temporary), dep["url"]], check=True)
        if sha(temporary) != dep["sha256"]:
            raise ValueError(f"Unexpected download for {target.name}")
        temporary.replace(target)
    if sha(target) != dep["sha256"]:
        raise ValueError(f"Unexpected cached content in {target}")
    return dep["group"], target


def neo_libraries(cache, minecraft, installer):
    profile = cache / "neo"
    libs = profile / "libraries/net/neoforged"
    patched = libs / f"minecraft-client-patched/{NEO}/minecraft-client-patched-{NEO}.jar"
    if not patched.is_file():
        version_dir = profile / "versions" / MC
        version_dir.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(minecraft, version_dir / f"{MC}.jar")
        (profile / "launcher_profiles.json").write_text('{"profiles":{}}')
        subprocess.run(["java", "-Djava.awt.headless=true", "-jar", str(installer),
                        "--installClient", str(profile)], cwd=cache, check=True)
    if not patched.is_file():
        raise FileNotFoundError(patched)
    return sorted(libs.rglob("*.jar"))


def write_entry(jar, name, data):
    entry = zipfile.ZipInfo(name, (2026, 12, 28, 0, 0, 0))
    entry.create_system = 3
    entry.compress_type = zipfile.ZIP_DEFLATED
    entry.external_attr = 0o100644 << 16
    jar.writestr(entry, data)


def as_json(metadata):
    return (json.dumps(metadata, indent=2, ensure_ascii=False) + "\n").encode()


def quilt_modules(api, metadata):
    # The normal 26.4.1 API needs Fabric Loader >=0.20, which Quilt does not provide.
    # Limit this compatibility change to bundled modules. Never alter a player's mods.
    metadata["depends"].pop("fabric-api")
    metadata["depends"].update({"quilt_loader": ">=0.30.2", "fabricloader": ">=0.19.5"})
    metadata["jars"] = []
    added = set()
    files = {"META-INF/NOTICE-Quilt.txt": NOTICE.encode()}
    with zipfile.ZipFile(api) as source:
        for item in json.loads(source.read("fabric.mod.json"))["jars"]:
            path = item["file"]
            with zipfile.ZipFile(io.BytesIO(source.read(path))) as module:
                info = json.loads(module.read("fabric.mod.json"))
                name = info["id"]
                if name not in QUILT_MODULES:
                    continue
                if info["license"] != "Apache-2.0" or not any(n.startswith("LICENSE") for n in module.namelist()):
                    raise ValueError(f"Missing module license: {name}")
                info["depends"].update({"quilt_loader": ">=0.30.2", "fabricloader": ">=0.19.5"})
                info["description"] = info.get("description", "") + " Loader metadata adapted for Quilt by Warlockery."
                buffer = io.BytesIO()
                with zipfile.ZipFile(buffer, "w") as dest:
                    for entry in module.namelist():
                        data = as_json(info) if entry == "fabric.mod.json" else module.read(entry)
                        write_entry(dest, entry, data)
                    write_entry(dest, "META-INF/NOTICE-Warlockery.txt", NOTICE.encode())
                files[path] = buffer.getvalue()
                metadata["jars"].append(item)
                # Do not require client-only UI modules on dedicated servers.
                if info.get("environment", "*") == "*":
                    metadata["depends"][name] = "*"
                added.add(name)
    if added != QUILT_MODULES:
        raise ValueError(f"Missing Quilt modules: {QUILT_MODULES - added}")
    return files


def compile_patch(loader, classpath, target):
    sources = sorted((ROOT / loader).rglob("*.java"))
    # Quilt takes its common classes from the Fabric compilation.
    if loader != "quilt":
        sources.extend(sorted((ROOT / "common").rglob("*.java")))
    if not sources:
        raise ValueError(f"Missing {loader} patch sources")
    subprocess.run(["javac", "-proc:none", "--release", "25", "-encoding", "UTF-8",
                    "-cp", os.pathsep.join(map(str, classpath)), "-d", str(target), *sources], check=True)
    return {p.relative_to(target).as_posix(): p.read_bytes() for p in sorted(target.rglob("*.class"))}


def assemble(loader, base, api, classes, output):
    label = "" if loader == "forge" else "-" + loader
    target = output / f"warlockery{label}-{VERSION}-mc{MC}.jar"
    files = dict(classes)
    with zipfile.ZipFile(base) as source:
        if "fabric.mod.json" in source.namelist():
            meta = json.loads(source.read("fabric.mod.json"))
            meta["version"] = VERSION
            if loader == "quilt":
                files.update(quilt_modules(api, meta))
            files["fabric.mod.json"] = as_json(meta)
        for name in ["META-INF/MANIFEST.MF", "META-INF/neoforge.mods.toml"]:
            if name in source.namelist():
                files[name] = source.read(name).replace(b"2.0.0", VERSION.encode())
        log = "META-INF/CHANGELOG-Warlockery.txt"
        files[log] = (ROOT / "changelog.txt").read_bytes() + b"\n" + source.read(log)
        icon = (ROOT.parents[1] / "src/main/resources/assets/warlockery/icon.png").read_bytes()
        for name in ["warlockery-icon.png", "assets/warlockery/icon.png"]:
            if name in source.namelist():
                files[name] = icon
        with zipfile.ZipFile(target, "w") as jar:
            for name in source.namelist():
                write_entry(jar, name, files.pop(name) if name in files else source.read(name))
            for name, data in sorted(files.items()):
                write_entry(jar, name, data)
    with zipfile.ZipFile(target) as jar:
        if len(set(jar.namelist())) != len(jar.namelist()) or jar.testzip():
            raise ValueError(f"Invalid archive: {target}")
    digest = sha(target)
    target.with_suffix(".jar.sha256").write_text(f"{digest}  {target.name}\n", newline="\n")
    print(digest, target.name, flush=True)


def build(cache, output):
    cache.mkdir(parents=True, exist_ok=True)
    output.mkdir(parents=True, exist_ok=True)
    deps = defaultdict(list)
    with ThreadPoolExecutor(5) as pool:
        for group, path in pool.map(lambda dep: fetch(cache, dep), json.loads((ROOT / "dependencies.json").read_text())):
            deps[group].append(path)
    mc, installer, api = deps["input"]
    deps["neoforge"] = neo_libraries(cache, mc, installer)
    with TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        with zipfile.ZipFile(api) as src:
            for jar in json.loads(src.read("fabric.mod.json"))["jars"]:
                path = tmp / Path(jar["file"]).name
                path.write_bytes(src.read(jar["file"]))
                deps["fabric"].append(path)
        compiled = {}
        for loader in ["forge", "neoforge", "fabric", "quilt"]:
            family = "fabric" if loader == "quilt" else loader
            base, = deps["base-" + family]
            cp = [base, *deps[family], *deps["mc"]]
            if loader != "neoforge":
                cp.append(mc)
            compiled[loader] = compile_patch(loader, cp, tmp / loader)
            patch = compiled[family] | compiled[loader]
            assemble(loader, base, api, patch, output)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache", type=Path, default=ROOT / "build" / "cache")
    parser.add_argument("--output", type=Path, default=ROOT / "build" / "release")
    args = parser.parse_args()
    build(args.cache.resolve(), args.output.resolve())

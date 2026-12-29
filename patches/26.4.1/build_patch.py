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
import discovery

ROOT = Path(__file__).resolve().parent
VERSION = "2.0.3"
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
    # The installer's private Gson classes shadow Minecraft's API on the compiler classpath.
    return sorted(p for p in libs.rglob("*.jar") if not p.name.startswith("installertools-"))


def forge_api():
    project = ROOT / "forge-api"
    wrapper = ROOT.parents[1] / "gradle/wrapper/gradle-wrapper.jar"
    subprocess.run(["java", "-classpath", str(wrapper), "org.gradle.wrapper.GradleWrapperMain",
                    "--daemon", "--parallel", "--max-workers=24", "exportPatchedApi"], cwd=project, check=True)
    api = project / "build/api/forge-26.4.1-68.0.1.jar"
    with zipfile.ZipFile(api) as jar:
        for name in ("net/minecraft/world/item/ItemStack", "net/minecraft/world/level/block/entity/BlockEntity"):
            jar.getinfo(name + ".class")
    return api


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


def prepare_sources(target):
    # Other game versions still consume the original source trees as their baseline.
    for kind in ("common", "forge", "neoforge", "fabric", "quilt"):
        shutil.copytree(ROOT / kind, target / kind)
    shutil.copytree(ROOT / "fixes/common", target / "common", dirs_exist_ok=True)
    shutil.copytree(ROOT / "fixes/neoforge", target / "neoforge", dirs_exist_ok=True)
    subprocess.run(["git", "apply", str(ROOT / "fixes/machines.patch")], cwd=target, check=True)
    return target


def compile_patch(loader, classpath, target, source_root):
    sources = sorted((source_root / loader).rglob("*.java"))
    # Quilt takes its common classes from the Fabric compilation.
    if loader != "quilt":
        sources.extend(sorted((source_root / "common").rglob("*.java")))
    if not sources:
        raise ValueError(f"Missing {loader} patch sources")
    return compile_sources(sources, classpath, target)


def compile_sources(sources, classpath, target):
    subprocess.run(["javac", "-proc:none", "--release", "25", "-encoding", "UTF-8",
                    "-cp", os.pathsep.join(map(str, classpath)), "-d", str(target), *sources], check=True)
    return {p.relative_to(target).as_posix(): p.read_bytes() for p in sorted(target.rglob("*.class"))}


def machine_resources(source, files, loader):
    config = "warlockery.mixins.json"
    mixins = json.loads(source.read(config))
    mixins["mixins"].append("SilverFurnaceMixin")
    if loader == "neoforge":
        mixins["client"].append("client.RrvFluidTintMixin")
    files[config] = as_json(mixins)
    # Replacing a filled cauldron would silently discard its contents.
    tag = "data/warlockery/tags/block/anointable_cauldrons.json"
    files[tag] = as_json({"replace": False, "values": ["minecraft:cauldron"]})
    # In 26.4.1 the blast furnace doubles speed itself, just as for vanilla ores.
    for metal in ("silver", "delvealloy"):
        path = f"data/warlockery/recipe/{metal}_ingot_from_blasting.json"
        recipe = json.loads(source.read(path))
        recipe["cookingtime"] = 200
        files[path] = as_json(recipe)


def assemble(loader, base, api, classes, output, reference):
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
        notes = (ROOT / "changelog.txt").read_bytes()
        if not reference:
            machine_resources(source, files, loader)
            marker = b"Warlockery 2.0.2"
            heading, previous = notes.split(marker, 1)
            notes = heading.rstrip() + b"\n" + (ROOT / "fixes/changelog.txt").read_bytes().rstrip() + b"\n\n" + marker + previous
        files[log] = notes + b"\n" + source.read(log)
        prefix = 'data/warlockery/recipe/'
        recipes = {name[len(prefix):-5] for name in source.namelist() if name.startswith(prefix) and name.endswith('.json')}
        def emit(path, data):
            files[path] = data.encode() if isinstance(data,str) else as_json(data)
        discovery.generate(MC, recipes, emit)
        discovery.supplement_pack(source, emit)
        pack_paths = set(source.namelist()).union(files)
        # Keep the original book and its page order. Extend "Your First Familiar" in each language.
        for locale, note in json.loads((ROOT / "familiar-headgear.json").read_bytes()).items():
            path = f"assets/warlockery/lang/{locale}.json"
            language = json.loads(source.read(path))
            shared = discovery.messages(locale)
            discovery.check_item_groups(pack_paths, shared, locale)
            language.update(shared)
            language["manual.warlockery.creatures.bonds"] += "\n\n" + note
            files[path] = as_json(language)
        icon = (ROOT.parents[1] / "src/main/resources/assets/warlockery/icon.png").read_bytes()
        for name in ["warlockery-icon.png", "assets/warlockery/icon.png"]:
            if name in source.namelist():
                files[name] = icon
        with zipfile.ZipFile(target, "w") as jar:
            for name in source.namelist():
                # The old, private recipe fallback was superseded by the live furnace observer.
                if name == "com/kadamitas/warlockery/block/entity/MagicMachineBlockEntity$FurnaceProcess.class":
                    continue
                write_entry(jar, name, files.pop(name) if name in files else source.read(name))
            for name, data in sorted(files.items()):
                write_entry(jar, name, data)
    with zipfile.ZipFile(target) as jar:
        if len(set(jar.namelist())) != len(jar.namelist()) or jar.testzip():
            raise ValueError(f"Invalid archive: {target}")
    digest = sha(target)
    target.with_suffix(".jar.sha256").write_text(f"{digest}  {target.name}\n", newline="\n")
    print(digest, target.name, flush=True)


def build(cache, output, reference=False):
    if output.resolve() == (ROOT / "build/release").resolve() and any(output.glob("*.jar")):
        raise FileExistsError("Existing release builds are preserved. Choose a separate --output directory.")
    cache.mkdir(parents=True, exist_ok=True)
    output.mkdir(parents=True, exist_ok=True)
    deps = defaultdict(list)
    with ThreadPoolExecutor(5) as pool:
        inputs = json.loads((ROOT / "dependencies.json").read_text())
        if reference:
            inputs = [d for d in inputs if d["group"] != "jei"]
        for group, path in pool.map(lambda dep: fetch(cache, dep), inputs):
            deps[group].append(path)
    mc, installer, api = deps["input"]
    deps["neoforge"] = neo_libraries(cache, mc, installer)
    deps["forge"].insert(0, forge_api())
    with TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        sources = ROOT if reference else prepare_sources(tmp / "sources")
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
            if not reference and family != "fabric":
                # Compile against the pinned annotations. Each loader provides Mixin at runtime.
                mixin, = (path for path in deps["fabric"] if path.name.startswith("sponge-mixin-"))
                cp.append(mixin)
            if loader != "neoforge":
                cp.append(mc)
            compiled[loader] = compile_patch(loader, cp, tmp / loader, sources)
            patch = compiled[family] | compiled[loader]
            if not reference and loader in ("fabric", "neoforge"):
                # Compile the optional viewer separately so Quilt still gets the base Fabric code.
                category = sorted((ROOT / "fixes/jei").rglob("*.java"))
                patch.update(compile_sources(category, [tmp / loader, *cp, *deps["jei"]], tmp / (loader + "-jei")))
            assemble(loader, base, api, patch, output, reference)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache", type=Path, default=ROOT / "build" / "cache")
    parser.add_argument("--reference", action="store_true", help="Reproduce the original 2.0.3 baseline")
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    output = args.output or ROOT / "build" / ("reference" if args.reference else "verified")
    build(args.cache.resolve(), output.resolve(), args.reference)

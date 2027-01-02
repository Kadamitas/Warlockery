"""Test the packaged Minecraft 26.4.1 Quilt JAR after prepareQuiltRuntime (server) or prepareQuiltClient (both)."""
from __future__ import annotations

import argparse
import hashlib
from io import BytesIO
import json
import os
from pathlib import Path
import platform
import re
import shutil
import subprocess
import tempfile
import time
import xml.etree.ElementTree as ET
from zipfile import ZipFile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
GRADLE = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
LOOM = GRADLE / "caches/fabric-loom/26.4.1"
PROPS = dict(line.split("=", 1) for line in (ROOT / "gradle.properties").read_text("utf8").splitlines()
             if "=" in line and not line.startswith("#"))
VERSION = PROPS["mod_version"]
API = PROPS["fabric_api_version"]
LOADER = PROPS["quilt_loader_version"]
MC = PROPS["minecraft_version"]
MODULES = set(json.loads((HERE / "modules.json").read_text("utf8")))
SUFFIX = f"{VERSION}-mc{MC}"
TESTS = ROOT / "src/serverGameTest/resources/data/warlockery/test_instance"
EXE = ".exe" if os.name == "nt" else ""


def configure(build_dir):
    """Keep the launch isolated when several Gradle builds share this checkout."""
    global BUILD, RUNTIME, MOD, COMPANION
    output = (ROOT / Path(build_dir)).resolve()
    BUILD = output / "quilt"
    RUNTIME = BUILD / "runtime"
    MOD = BUILD / "libs" / f"warlockery-quilt-{SUFFIX}.jar"
    COMPANION = output / "gametest-libs" / f"warlockery-fabric-{SUFFIX}-gametests.jar"


configure("build")


def check(ok, message):
    if not ok:
        raise RuntimeError(message)


def java_home():
    candidates = []
    if os.environ.get("JAVA_HOME"):
        candidates.append(Path(os.environ["JAVA_HOME"]))
    if exe := shutil.which("javac"):
        candidates.append(Path(exe).resolve().parents[1])
    candidates.extend((GRADLE / "jdks").glob("*"))
    for home in candidates:
        release = home / "release"
        if (release.is_file() and (home / "bin" / ("javac" + EXE)).is_file()
                and re.search(r'^JAVA_VERSION="25[."]', release.read_text("utf8"), re.MULTILINE)):
            return home / "bin"
    raise RuntimeError("Set JAVA_HOME to a JDK 25 installation.")


def digest(path, algorithm="sha256"):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, algorithm).hexdigest()


def loader_libraries():
    jars = sorted((RUNTIME / "loader").glob("*.jar"))
    check(RUNTIME / "loader" / f"quilt-loader-{LOADER}.jar" in jars,
          "Run Gradle prepareQuiltRuntime to resolve the Quilt Loader dependencies")
    return jars


def platform_matches(name):
    system = {"Windows": "windows", "Linux": "linux", "Darwin": "osx"}[platform.system()]
    if "natives-" not in name:
        return True
    target = name.rsplit("natives-", 1)[1]
    variant = "arm64" if platform.machine().lower() in ("arm64", "aarch64") else ""
    return target == ("macos" if system == "osx" else system) + ("-" + variant if variant else "")


def game_libraries(mode):
    if mode == "server":
        with ZipFile(LOOM / "minecraft-server.jar") as bundle:
            for line in bundle.read("META-INF/libraries.list").decode("utf8").splitlines():
                expected, _, relative = line.split("\t")
                path = RUNTIME / "META-INF/libraries" / relative
                check(path.is_file() and digest(path) == expected, f"Unexpected server library {path}")
                yield path
        yield LOOM / "minecraft-extracted_server.jar"
    else:
        game = json.loads((LOOM / "mojang_minecraft_info.json").read_bytes())
        check(game["id"] == "26.4.1" and game["assetIndex"]["id"] == "36", "Wrong Minecraft metadata")
        system = {"Windows": "windows", "Linux": "linux", "Darwin": "osx"}[platform.system()]
        for library in game["libraries"]:
            rules = library.get("rules", [])
            allowed = not rules
            for rule in rules:
                if rule.get("os", {}).get("name", system) == system:
                    allowed = rule["action"] == "allow"
            if allowed and platform_matches(library["name"]):
                artifact = library["downloads"]["artifact"]
                path = BUILD / "client-libraries" / Path(artifact["path"]).name
                check(path.is_file() and digest(path, "sha1") == artifact["sha1"],
                      f"Missing or stale client library {path}. Run Gradle prepareQuiltClient")
                yield path
        yield LOOM / "minecraft-client.jar"


def check_bundle():
    """Verify the package and compare every selected API payload with the unmodified upstream module."""
    check(MC == "26.4.1", "The Quilt verification setup targets Minecraft 26.4.1")
    check(MOD.is_file(), f"Build the Quilt JAR first: {MOD}")
    stock = RUNTIME / "reference" / f"fabric-api-{API}.jar"
    check(stock.is_file(), "Run prepareQuiltRuntime to stage the Fabric API comparison source")
    versions = {}
    with ZipFile(MOD) as shared, ZipFile(stock) as upstream:
        descriptor = json.loads(shared.read("fabric.mod.json"))
        dependencies = descriptor["depends"]
        check(descriptor["id"] == "warlockery" and descriptor["version"] == VERSION
              and dependencies.get("quilt_loader") == ">=" + LOADER
              and dependencies.get("fabricloader") == ">=0.19.5"
              and dependencies.get("minecraft") in (MC, "=" + MC) and "fabric-api" not in dependencies,
              "Expected the bundled Warlockery Quilt build")
        check("META-INF/NOTICE-Quilt.txt" in shared.namelist(), "Missing module notice")
        for entry in descriptor["jars"]:
            path = entry["file"]
            with ZipFile(BytesIO(shared.read(path))) as packed, ZipFile(BytesIO(upstream.read(path))) as original:
                info = json.loads(packed.read("fabric.mod.json"))
                name = info["id"]
                check(name in MODULES and name not in versions, f"Unexpected or duplicate module {name}")
                check(info["license"] == "Apache-2.0" and info["depends"]["quilt_loader"] == ">=" + LOADER
                      and info["depends"]["fabricloader"] == ">=0.19.5", f"Wrong metadata for {name}")
                if info.get("environment", "*") == "*":
                    check(dependencies.get(name) == "*", f"Missing required module {name}")
                versions[name] = info["version"]
                untouched = {p for p in original.namelist() if not p.endswith("/")}
                check(set(packed.namelist()) == untouched | {"META-INF/NOTICE-Warlockery.txt"},
                      f"Changed API file list in {name}")
                for file in untouched - {"fabric.mod.json"}:
                    check(packed.read(file) == original.read(file), f"Modified {name} payload {file}")
    check(versions.keys() == MODULES, "Incomplete Quilt module bundle")
    return versions


def expected_tests():
    check(COMPANION.is_file(), f"Build the serverGameTestJar fixture first: {COMPANION}")
    resources = {path.relative_to(TESTS).as_posix() for path in TESTS.rglob("*.json")}
    prefix = "data/warlockery/test_instance/"
    with ZipFile(COMPANION) as fixture:
        packaged = {f[len(prefix):] for f in fixture.namelist() if f.startswith(prefix) and f.endswith(".json")}
        check(resources and packaged == resources, f"Stale GameTest fixture resources: {resources ^ packaged}")
        check(json.loads(fixture.read("fabric.mod.json"))["id"] == "warlockery_gametests",
              "The companion does not register Warlockery GameTests")
    return {"warlockery:" + name[:-5] for name in resources} | {"minecraft:always_pass"}


def cp(paths):
    return '"' + os.pathsep.join(path.as_posix() for path in paths) + '"'


def run_process(command, folder, **kwargs):
    flags = subprocess.CREATE_NO_WINDOW | subprocess.BELOW_NORMAL_PRIORITY_CLASS if os.name == "nt" else 0
    return subprocess.run(command, cwd=folder, stdin=subprocess.DEVNULL, creationflags=flags, **kwargs)


def client_probe(folder, java, runtime):
    # Compile a separate test-only mod against the packaged JAR and the API actually used by this run.
    classes = folder / "probe"
    classes.mkdir()
    compiler = [*runtime, MOD]
    with ZipFile(MOD) as fabric:
        for path in fabric.namelist():
            if path.startswith(("META-INF/jars/fabric-api-base-", "META-INF/jars/fabric-lifecycle-events-v1-")):
                dep = folder / Path(path).name
                dep.write_bytes(fabric.read(path))
                compiler.append(dep)
    args = ["-encoding UTF-8", "-proc:none", "-classpath", cp(compiler), "-d probe",
            *['"' + (HERE / source).as_posix() + '"' for source in ("ManualProbe.java", "QuietWindow.java")]]
    (folder / "javac.args").write_text("\n".join(args), "utf8")
    run_process([java / ("javac" + EXE), "@javac.args"], folder, check=True, timeout=90)
    manifest = {"schemaVersion": 1, "id": "warlockery_quilt_probe", "version": "1.0", "environment": "client",
                "entrypoints": {"client": ["test.warlockery.quilt.ManualProbe"]}, "mixins": ["probe.mixins.json"],
                "depends": {"quilt_loader": LOADER, "warlockery": VERSION, "fabric-lifecycle-events-v1": "*"}}
    mixins = {"required": True, "package": "test.warlockery.quilt.mixin", "injectors": {"defaultRequire": 1},
              "client": ["QuietWindow", "QuietMouse", "KeepCursor"]}
    with ZipFile(folder / "mods/manual-probe.jar", "w") as probe:
        probe.writestr("fabric.mod.json", json.dumps(manifest))
        probe.writestr("probe.mixins.json", json.dumps(mixins))
        for path in classes.rglob("*.class"):
            probe.write(path, path.relative_to(classes).as_posix())
    assets = LOOM.parent / "assets"
    check((assets / "indexes/26.4.1-36.json").exists(), "Run Gradle prepareQuiltClient to download Minecraft assets")
    (folder / "options.txt").write_text(
        'onboardAccessibility:false\npauseOnLostFocus:false\nsoundCategory_master:0.0\nmaxFps:30\n'
        'enableVsync:false\nfullscreen:false\npreferredGraphicsBackend:"opengl"\nrenderDistance:4\n'
        'simulationDistance:5\nguiScale:2\nshowAutosaveIndicator:false\ntutorialStep:none\n', "utf8")
    return ["-XX:TieredStopAtLevel=1", "-Dmax.bg.threads=1", "-Dorg.lwjgl.system.allocator=system", "-cp", cp(runtime),
            "org.quiltmc.loader.impl.launch.knot.KnotClient", "--version", "26.4.1", "--gameDir", ".",
            "--assetsDir", f'"{assets.as_posix()}"', "--assetIndex", "26.4.1-36", "--width", "1280",
            "--height", "800", "--username", "ManualProbe", "--accessToken", "0", "--versionType",
            "development", "--disableMultiplayer", "--disableChat", "--uuid", "00000000-0000-4000-8000-000000000001"]


def verify_run(mode, log, expected, report, versions):
    check(f"Loading Minecraft 26.4.1 with Quilt Loader {LOADER}" in log, "Wrong loader or game")
    for mod, version in (("warlockery", VERSION), ("fabric-api-base", versions["fabric-api-base"]),
                         ("fabric-networking-api-v1", versions["fabric-networking-api-v1"])):
        check(re.search(rf"\| {re.escape(mod)}\s+\| {re.escape(version)}\s+\|", log),
              f"Missing {mod} {version} in the Quilt mod table")
    if mode == "client":
        for marker in ("QUIET_QUILT_WINDOW", "OpenAL Soft on No Output", "QUILT_MANUAL_PASS"):
            check(marker in log, f"Missing client verification marker {marker}")
        check("QUILT_MANUAL_FAIL" not in log and "Error executing task on Client" not in log, "Client probe failed")
        return
    cases = list(ET.parse(report).iter("testcase"))
    names = {case.get("name") for case in cases}
    failed = [c.get("name") for c in cases if len(c)]
    check(not failed, f"Failed or skipped server tests: {failed}")
    check(len(cases) == len(names), "Duplicate GameTest")
    check(names == expected, f"GameTest registration mismatch: {names ^ expected}")
    check(f"All {len(cases)} required tests passed" in log, "Server did not complete every required GameTest")


def run(mode):
    versions = check_bundle()
    java = java_home()
    expected = expected_tests() if mode == "server" else set()
    runs = BUILD / "runs"
    runs.mkdir(parents=True, exist_ok=True)
    folder = Path(tempfile.mkdtemp(prefix=time.strftime(mode + "-%Y%m%d-%H%M%S-"), dir=runs))
    print(f"QUILT_RUN_DIR={folder}", flush=True)
    mods = folder / "mods"
    mods.mkdir()
    files = [MOD]
    if mode == "server":
        gametest = RUNTIME / "mods/quilt-test-api.jar"
        check(gametest.is_file(), "Run Gradle prepareQuiltRuntime to prepare the GameTest API")
        files.extend([COMPANION, gametest])
    for dep in files:
        shutil.copyfile(dep, mods / dep.name)
    runtime = [*loader_libraries(), *game_libraries(mode)]
    args = ["--enable-native-access=ALL-UNNAMED", "-XX:ActiveProcessorCount=4", "-Xmx3400m",
            "-Dloader.noGui=true", "-Dloader.disable_forked_guis=true", "-Dfabric.noGui=true", "-Djava.awt.headless=true"]
    env = os.environ.copy()
    console = folder / "console.log"
    report = folder / "results/test-results.xml"
    if mode == "client":
        env.update(ALSOFT_DRIVERS="null", SDL_WINDOW_ACTIVATE_WHEN_SHOWN="0", SDL_WINDOW_ACTIVATE_WHEN_RAISED="0",
                   SDL_MOUSE_AUTO_CAPTURE="0", SDL_VIDEO_ALLOW_SCREENSAVER="1")
        args.append(f'"-Dorg.lwjgl.system.SharedLibraryExtractPath={folder.as_posix()}/natives"')
        args.extend(client_probe(folder, java, runtime))
    else:
        report.parent.mkdir()
        args.extend(["-Dfabric-api.gametest", "-Dfabric-api.gametest.report-file=results/test-results.xml",
                     "-cp", cp(runtime), "org.quiltmc.loader.impl.launch.knot.KnotServer", "nogui"])
    (folder / "java.args").write_text("\n".join(args), "utf8")
    with console.open("wb") as out:
        result = run_process([java / ("java" + EXE), "@java.args"], folder, stdout=out, stderr=subprocess.STDOUT,
                             timeout=480, env=env)
    log = console.read_text("utf8", errors="replace")
    (folder / "exit.txt").write_text(str(result.returncode), "utf8")
    check(result.returncode == 0, f"Exit code {result.returncode}. Inspect {console}\n{log[-1800:]}")
    for dep in files:
        check(digest(dep) == digest(mods / dep.name), f"{dep.name} changed during validation")
    verify_run(mode, log, expected, report, versions)
    summary = {"mode": mode, "runDir": str(folder), "log": str(console), "passed": True,
               "report": str(report) if mode == "server" else None, "tests": len(expected) if expected else 1,
               "sha256": digest(mods / MOD.name), "loader": LOADER, "minecraft": MC, "version": VERSION,
               "apiModules": versions}
    data = json.dumps(summary, indent=2) + "\n"
    (folder / "verified.json").write_text(data, "utf8")
    (BUILD / f"last-{mode}.json").write_text(data, "utf8")
    print(f"Quilt {mode} passed. {summary['tests']} checks. Log: {console}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("client", "server"))
    parser.add_argument("--build-dir", type=Path, default=Path("build"),
                        help="Project-relative or absolute Gradle build output directory")
    options = parser.parse_args()
    configure(options.build_dir)
    run(options.mode)

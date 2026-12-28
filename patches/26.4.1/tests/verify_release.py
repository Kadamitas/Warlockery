"""Check the exact four-file release, including loader identities and unchanged 2.0.0 payloads."""
from hashlib import sha256
import io
import json
from pathlib import Path
import subprocess
import sys
import tomllib
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
OUT = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "build/release"
CACHE = ROOT / "build/cache"
MODULES = set(json.loads((ROOT / "quilt-modules.json").read_text()))
JARS = {"forge": "warlockery", "neoforge": "warlockery-neoforge",
        "fabric": "warlockery-fabric", "quilt": "warlockery-quilt"}


def verify_quilt(archive, meta):
    assert meta["depends"]["quilt_loader"] == ">=0.30.2"
    assert "fabric-api" not in meta["depends"]
    ids = set()
    with ZipFile(CACHE / "fabric-api-0.170.1+26.4.1.jar") as api:
        for entry in meta["jars"]:
            name = entry["file"]
            with ZipFile(io.BytesIO(archive.read(name))) as bundled, ZipFile(io.BytesIO(api.read(name))) as original:
                mod = json.loads(bundled.read("fabric.mod.json"))
                ids.add(mod["id"])
                assert mod["depends"]["quilt_loader"] == ">=0.30.2"
                assert mod["depends"]["fabricloader"] == ">=0.19.5"
                assert set(mod["depends"]) <= MODULES | {"fabricloader", "quilt_loader", "minecraft", "java"}
                for member in original.namelist():
                    if member != "fabric.mod.json":
                        assert original.read(member) == bundled.read(member), member
                if mod.get("environment") == "client":
                    assert mod["id"] not in meta["depends"]
    assert ids == MODULES and len(meta["jars"]) == len(ids)


def verify_empty_hand(file):
    # Inspect the shipped method. A later fallback cannot protect ItemAccess.forStack.
    listing = subprocess.check_output([
        "javap", "-classpath", str(file), "-c", "-p",
        "com.kadamitas.warlockery.block.MagicMachineBlock",
    ], text=True)
    method = listing.split(" useItemOn(", 1)[1].split("Code:", 1)[1].split("\n\n", 1)[0]
    instructions = [line.split(":", 1)[1].strip() for line in method.splitlines() if line.strip()]
    assert instructions[0] == "aload_1" and "ItemStack.isEmpty:()Z" in instructions[1]
    assert instructions[2].startswith("ifeq") and "TRY_WITH_EMPTY_HAND" in instructions[3]
    assert instructions[4] == "areturn", "Empty hands must delegate before accessing a machine"


def verify(loader):
    name = JARS[loader]
    family = "fabric" if loader == "quilt" else loader
    file = OUT / f"{name}-2.0.2-mc26.4.1.jar"
    digest = sha256(file.read_bytes()).hexdigest()
    assert Path(str(file) + ".sha256").read_text().split() == [digest, file.name]
    sources = {p.relative_to(ROOT / kind).with_suffix("").as_posix()
               for kind in {"common", family, loader} for p in (ROOT / kind).rglob("*.java")}
    with ZipFile(file) as jar, ZipFile(CACHE / f"{JARS[family]}-2.0.0-mc26.4.1.jar") as base:
        assert jar.testzip() is None
        assert set(base.namelist()) <= set(jar.namelist())
        assert b"Implementation-Version: 2.0.2" in jar.read("META-INF/MANIFEST.MF")
        assert jar.read("META-INF/CHANGELOG-Warlockery.txt").startswith(b"Warlockery 2.0.2\n")
        assert all(name + ".class" in jar.namelist() for name in sources)
        for path in jar.namelist():
            if path.endswith(".class") and path.split("$")[0].removesuffix(".class") not in sources:
                assert jar.read(path) == base.read(path), path
            if path.startswith(("data/", "assets/")) and not path.endswith("/icon.png"):
                assert jar.read(path) == base.read(path), path
        prefix = "com/kadamitas/warlockery/"
        for path in ("entity/guard/VillageGuardEntity.class", "world/VillageGuardRuntime.class"):
            assert b"isProtectedMage" in jar.read(prefix + path), (loader, path)
        client = jar.read(prefix + "client/WarlockeryClient.class")
        if family == "fabric":
            meta = json.loads(jar.read("fabric.mod.json"))
            assert meta["id"] == "warlockery" and meta["version"] == "2.0.2"
            assert meta["depends"]["minecraft"] == "=26.4.1"
            assert b"submitPlayerArm" in jar.read(prefix + "mixin/client/ItemInHandRendererMixin.class")
            assert b"WarlockeryClient$1" in client
            if loader == "quilt":
                verify_quilt(jar, meta)
            else:
                assert "quilt_loader" not in meta["depends"] and "fabric-api" in meta["depends"]
        else:
            neo = loader == "neoforge"
            metadata = "META-INF/neoforge.mods.toml" if neo else "META-INF/mods.toml"
            meta = tomllib.loads(jar.read(metadata).decode())
            assert meta["mods"][0]["modId"] == "warlockery"
            assert meta["mods"][0]["version"] == ("2.0.2" if neo else "${file.jarVersion}")
            assert any(dep["modId"] == "minecraft" and dep["versionRange"] == "[26.4.1]"
                       for dep in meta["dependencies"]["warlockery"])
            assert b"ClientRegistrations$1" in jar.read(prefix + "client/ClientRegistrations.class")
            if neo:
                verify_empty_hand(file)
                assert b"ModifyClientRegistriesEvent" not in client
                assert b"getId" in client and b"RegisterEvent" in client
                assert b"ClientRegistrations$3" in jar.read(prefix + "client/ClientRegistrations.class")
    print(f"Verified {file.name}")


if __name__ == "__main__":
    if not __debug__:
        raise RuntimeError("Run checks without -O")
    assert len(list(OUT.glob("*.jar"))) == 4
    for loader in JARS:
        verify(loader)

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
sys.path.insert(0, str(ROOT))
import discovery
OUT = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "build/release"
CACHE = ROOT / "build/cache"
MODULES = set(json.loads((ROOT / "quilt-modules.json").read_text()))
JARS = {"forge": "warlockery", "neoforge": "warlockery-neoforge",
        "fabric": "warlockery-fabric", "quilt": "warlockery-quilt"}
# Only these exact binaries predate the machine fixes. Every other build must
# include the new classes, the hook and the corrected data on all four loaders.
REFERENCE = {
    "forge": "986dfbbfaeff9c8158a93f86631114ce61855dc5a38c11149886ff494380354c",
    "neoforge": "fd4ad7d7dd8221ae992b25f635db24cad62cace153e37a688d69a8a415030df0",
    "fabric": "0ddb88fe3b98c109a25b661b5e8eeb7117d6722f83e6f4e3cf888438ded15ed0",
    "quilt": "13f471b0f3cd6db9eb4bff8a8a367f448d6fc3bc296768dcfe58396fe343b02a",
}


BEFORE_VIEWER = {
    "neoforge": "a4722163c46f29da4677d1acaae7d65af2d1ef081c194716cefd32203439e790",
    "fabric": "b3a7f3996290eb3f48edf21fba5e1724b3a4cc59cc390e484307d2be4b2004ce",
}


BEFORE_RRV_NEO = "ecefb50e5fd34f79ddeedf5776bf1b18ab69982c29cc0c9cab4cff478cddbff3"


def verify_machine_fixes(jar, base, family, rrv_fix):
    prefix = "com/kadamitas/warlockery/"
    config = "warlockery.mixins.json"
    mixins = json.loads(base.read(config))
    mixins["mixins"].append("SilverFurnaceMixin")
    if rrv_fix:
        mixins["client"].append("client.RrvFluidTintMixin")
        renderer = jar.read(prefix + "mixin/client/RrvFluidTintMixin.class")
        for token in (b"cc.cassian.rrv.client.extra.FluidItemSpecialRenderer", b"getColor",
                      b"colorAsStack(Lnet/neoforged/neoforge/fluids/FluidStack;)I",
                      b"(Lnet/minecraft/core/TypedInstance;)I", b"mixin/Pseudo;"):
            assert token in renderer, token
        assert not any(n.startswith("cc/cassian/rrv/") for n in jar.namelist())
    assert json.loads(jar.read(config)) == mixins
    hook = jar.read(prefix + "mixin/SilverFurnaceMixin.class")
    assert b"setRecipeUsed" in hook and b"SilverFurnaceLedger" in hook
    assert b"WarlockerySilverSmelts" in jar.read(prefix + "crafting/SilverFurnaceLedger.class")
    observer = jar.read(prefix + "crafting/SilverVatFurnaceObserver.class")
    assert b"SilverFurnaceLedger" in observer and b"RecordedSmelts" in observer
    camp = jar.read(prefix + "entity/goblin/HobgoblinCamp.class")
    assert b"setWantedPosition" in camp and b"noCollision" in camp and b"BoundedEntityQuery" in camp
    if family == "fabric":
        machine = jar.read(prefix + "block/entity/MagicMachineBlockEntity.class")
        assert b"extractDroplets" in machine and b"insertWaterDroplets" in machine
    tag = "data/warlockery/tags/block/anointable_cauldrons.json"
    expected = {tag: {"replace": False, "values": ["minecraft:cauldron"]}}
    for metal in ("silver", "delvealloy"):
        path = f"data/warlockery/recipe/{metal}_ingot_from_blasting.json"
        expected[path] = dict(json.loads(base.read(path)), cookingtime=200)
    for name, data in expected.items():
        assert json.loads(jar.read(name)) == data, name
    return expected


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


def verify_203(jar, family):
    prefix = "com/kadamitas/warlockery/"
    machine = "block/entity/MagicMachineBlockEntity"
    port = machine if family == "fabric" else machine + "$FluidPort"
    checks = {
        "block/entity/AltarBlockEntity": ("AltarGardenScan",),
        "block/entity/AltarGardenScan": ("getChunkNow",),
        "block/entity/MachineOwnership": ("getChunkNow", "getBlockEntities"),
        port: ("MachineOwnership",),
        "crafting/SilverVatFurnaceObserver": ("getChunkNow", "getBlockEntities", "getBlockEntityNbt",
                                             "FurnaceId", "RecipesUsed", "cooking_time_spent", "ObservedRecipe"),
        "menu/MachineMenu$RestrictedSlot": ("isActive", "mayPickup", "mayPlace"),
        "client/MachineScreen": ("updateSlotWidgets", "setSlotWidgets", "isActive", "MachineGuideScreen"),
        "client/MachineGuideScreen": ("RecipeViewerCatalog", "machineInputs", "optional_jar", "filter"),
        "client/DedicatedCreatureRenderer": ("FamiliarHeadLayer",),
        "client/FamiliarHeadLayer": ("FamiliarCatModel", "OwlModel", "ToadModel"),
        "entity/familiar/AnimalFamiliarMob": ("changeHeadgear", "getDefaultDimensions"),
        "entity/ActiveFamiliarData": ("Headgear",),
        "world/VillageDistricts": ("VillageRiverPort", "gatePositions"),
        "world/VillageRiverPort": ("getChunkNow", "RiverBridge", "markTrail"),
        "world/RiverBridge": ("RiverWharf", "gatehouse", "spire"),
        "world/RiverWharf": ("openWater", "cottage"),
        "world/RiverWorks": ("naturalBase", "MagicBlockProtection", "isProtectedBlock"),
    }
    if family == "fabric":
        checks["util/FluidContents"] = ("droplets", "milliBuckets", "fromDroplets")
        checks[machine + "$PipeView"] = ("getAmount", "getResource", "pipeOpen")
    for name, symbols in checks.items():
        data = jar.read(prefix + name + ".class")
        for symbol in symbols:
            assert symbol.encode() in data, (name, symbol)
    assert prefix + machine + "$FurnaceProcess.class" not in jar.namelist()
    # Match the exact class-pool string. getBlockEntityNbt is a read of an existing tag.
    for name in ("block/entity/MachineOwnership", "crafting/SilverVatFurnaceObserver"):
        assert b"\x01\x00\x0egetBlockEntity" not in jar.read(prefix + name + ".class"), name
    for path in jar.namelist():
        assert not path.endswith((".java", "AGENTS.md")) and ".codex-local" not in path
        assert (path.endswith("/") or "/test_instance/" not in path)
        assert not path.endswith(("/SilverVatEdges.class", "/MachineRecipeButton.class"))
        assert not path.startswith(prefix + "world/RiverVillageTests")
        if path in ("warlockery-icon.png", "assets/warlockery/icon.png"):
            assert jar.read(path) == (ROOT.parents[1] / "src/main/resources/assets/warlockery/icon.png").read_bytes()


def verify(loader):
    name = JARS[loader]
    family = "fabric" if loader == "quilt" else loader
    file = OUT / f"{name}-2.0.3-mc26.4.1.jar"
    digest = sha256(file.read_bytes()).hexdigest()
    assert Path(str(file) + ".sha256").read_text().split() == [digest, file.name]
    sources = {p.relative_to(ROOT / kind).with_suffix("").as_posix()
               for kind in {"common", family, loader} for p in (ROOT / kind).rglob("*.java")}
    reference = digest == REFERENCE[loader]
    viewer_fix = not reference and loader in BEFORE_VIEWER and digest != BEFORE_VIEWER[loader]
    rrv_fix = viewer_fix and loader == "neoforge" and digest != BEFORE_RRV_NEO
    if not reference:
        fixes = ROOT / "fixes/common"
        sources.update(p.relative_to(fixes).with_suffix("").as_posix() for p in fixes.rglob("*.java"))
    category = "com/kadamitas/warlockery/compat/jei/MachineRecipeCategory"
    if viewer_fix:
        sources.add(category)
    if rrv_fix:
        sources.add("com/kadamitas/warlockery/mixin/client/RrvFluidTintMixin")
    with ZipFile(file) as jar, ZipFile(CACHE / f"{JARS[family]}-2.0.0-mc26.4.1.jar") as base:
        assert jar.testzip() is None
        removed = {"com/kadamitas/warlockery/block/entity/MagicMachineBlockEntity$FurnaceProcess.class"}
        assert set(base.namelist()) - set(jar.namelist()) == removed
        verify_203(jar, family)
        if viewer_fix:
            bytecode = jar.read(category + ".class")
            for token in (b"addRichTooltipCallback", b"getTagKey", b"tag.item", b"#warlockery:", b"addItemStacks"):
                assert token in bytecode, (file, token)
            assert not any(n.startswith("mezz/jei/") for n in jar.namelist())
        assert b"Implementation-Version: 2.0.3" in jar.read("META-INF/MANIFEST.MF")
        assert jar.read("META-INF/CHANGELOG-Warlockery.txt").startswith(b"Warlockery 2.0.3\n")
        assert all(name + ".class" in jar.namelist() for name in sources)
        notes = json.loads((ROOT / "familiar-headgear.json").read_bytes())
        languages = {f"assets/warlockery/lang/{locale}.json": text for locale, text in notes.items()}
        discovery_files = {}
        recipes = {Path(n).stem for n in jar.namelist() if n.startswith('data/warlockery/recipe/') and n.endswith('.json')}
        discovery.generate("26.4.1", recipes, discovery_files.__setitem__)
        assert len(discovery_files) == 21 and set(discovery_files) <= set(jar.namelist())
        discovery.supplement_pack(base, discovery_files.__setitem__)
        assert len(discovery_files) == 50
        if not reference:
            discovery_files.update(verify_machine_fixes(jar, base, family, rrv_fix))
            assert len(discovery_files) == 53
        stew = json.loads(jar.read('data/warlockery/recipe/stewraw.json'))
        assert stew['result'] == {'id':'warlockery:stewraw'} and len(stew['ingredients']) == 6
        assert json.loads(jar.read('data/warlockery/recipe/stew_from_smelting.json'))['ingredient'] == stew['result']['id']
        assert json.loads(jar.read('data/warlockery/warlockery_machine/oven_stew.json'))['inputs'][0]['ingredient'] == stew['result']['id']
        book = 'data/warlockery/advancement/recipes/'
        entries = [json.loads(jar.read(k)) for k in jar.namelist() if k.startswith(book) and k.endswith('.json')]
        assert len(entries) == 212
        assert b"crafting_stewraw" in jar.read("com/kadamitas/warlockery/item/manual/ManualProfile.class")
        assert b"#warlockery:stew_proteins" in jar.read("com/kadamitas/warlockery/client/ManualArticleCatalog.class")
        for entry in entries:
            reward, = entry['rewards']['recipes']
            recipe = json.loads(jar.read('data/warlockery/recipe/'+reward.split(':')[1]+'.json'))
            inputs = set(recipe.get('key',{}).values()) | set(recipe.get('ingredients',[]))
            if 'ingredient' in recipe:
                inputs.add(recipe['ingredient'])
            triggers = {c['conditions']['items'][0]['items'] for c in entry['criteria'].values()
                        if c['trigger']=='minecraft:inventory_changed'}
            assert inputs and inputs <= triggers, reward
            assert len(entry['requirements']) == 1 and set(entry['requirements'][0]) == entry['criteria'].keys(), reward
        assert languages.keys() == {n for n in base.namelist()
                                    if n.startswith("assets/warlockery/lang/") and n.endswith(".json")}
        item_groups = {'tag.item.warlockery.' + name.split('/tags/item/')[1][:-5].replace('/', '.')
                       for name in jar.namelist()
                       if name.startswith("data/warlockery/tags/item/") and name.endswith(".json")}
        assert len(item_groups) == 237 and len(languages) == 12
        assert 'tag.item.warlockery.alchemical_oven.fume_sources.breath_of_the_goddess' in item_groups
        for path in jar.namelist():
            if path.endswith(".class") and path.split("$")[0].removesuffix(".class") not in sources:
                assert jar.read(path) == base.read(path), path
            if path in languages:
                assert languages[path].strip(), path
                expected = json.loads(base.read(path))
                expected.update(discovery.messages(Path(path).stem))
                expected["manual.warlockery.creatures.bonds"] += "\n\n" + languages[path]
                actual = json.loads(jar.read(path))
                for key in item_groups:
                    assert actual.get(key, '').strip() and actual[key] != key, (path, key)
                if path.endswith('en_us.json'):
                    assert actual['tag.item.warlockery.foul_fume_saplings'] == 'Saplings for Foul Fumes'
                assert actual == expected, path
            elif path in discovery_files:
                value = discovery_files[path]
                assert (jar.read(path).decode() if isinstance(value,str) else json.loads(jar.read(path))) == value, path
            elif path.startswith(("data/", "assets/")) and not path.endswith("/icon.png"):
                assert jar.read(path) == base.read(path), path
        prefix = "com/kadamitas/warlockery/"
        for path in ("entity/guard/VillageGuardEntity.class", "world/VillageGuardRuntime.class"):
            assert b"isProtectedMage" in jar.read(prefix + path), (loader, path)
        client = jar.read(prefix + "client/WarlockeryClient.class")
        if family == "fabric":
            meta = json.loads(jar.read("fabric.mod.json"))
            assert meta["id"] == "warlockery" and meta["version"] == "2.0.3"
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
            assert meta["mods"][0]["version"] == ("2.0.3" if neo else "${file.jarVersion}")
            assert any(dep["modId"] == "minecraft" and dep["versionRange"] == "[26.4.1]"
                       for dep in meta["dependencies"]["warlockery"])
            assert b"ClientRegistrations$1" in jar.read(prefix + "client/ClientRegistrations.class")
            if neo:
                verify_empty_hand(file)
                assert b"ModifyClientRegistriesEvent" not in client
                assert b"getId" in client and b"RegisterEvent" in client
                assert b"ClientRegistrations$3" in jar.read(prefix + "client/ClientRegistrations.class")
    stage = "reference" if reference else "fixed"
    if digest in BEFORE_VIEWER.values() or digest == BEFORE_RRV_NEO:
        stage = "historical viewer build"
    print(f"Verified {file.name} ({stage})")
    return reference


if __name__ == "__main__":
    if not __debug__:
        raise RuntimeError("Run checks without -O")
    assert len(list(OUT.glob("*.jar"))) == 4
    builds = {verify(loader) for loader in JARS}
    assert len(builds) == 1, "Mixed reference and fixed binaries"
    old_viewers = [sha256((OUT / f"{JARS[k]}-2.0.3-mc26.4.1.jar").read_bytes()).hexdigest() == h
                   for k, h in BEFORE_VIEWER.items()]
    assert len(set(old_viewers)) == 1, "Mixed viewer patch levels"

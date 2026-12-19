"""Check all installable jars for the report fixes, including remapped client hooks."""
import json
from pathlib import Path
import re
import struct
import zipfile
from release_artifacts import installable_jar

ROOT = Path(__file__).resolve().parents[1]
VERSION = re.search(r"^mod_version=(.+)$", (ROOT / "gradle.properties").read_text(), re.M).group(1).strip()
PACKAGE = "org/betterLostItems/salts_animal_farm/"


def check_skins(jar, game):
    classic = game in ("1.20.1", "1.21.1")
    modern = game.startswith("26.")
    expected = {"sheep/sheep": 32, "sheep/sheep_fur" if classic else "sheep/sheep_wool": 32}
    if classic:
        expected.update({"cow/cow": 32, "pig/pig": 32, "chicken": 32})
    else:
        expected["sheep/sheep_wool_undercoat"] = 32
        for mob in ("pig", "cow", "chicken"):
            for climate in ("temperate", "warm", "cold"):
                name = f"{mob}_{climate}" if modern else f"{climate}_{mob}"
                expected[f"{mob}/{name}"] = 32 if mob == "chicken" else 64
    for color in ("brown", "gold", "black", "white", "white_splotched", "salt", "toast", "caerbannog"):
        expected["rabbit/" + ("rabbit_" if modern else "") + color] = 64 if modern else 32
    for skin, height in expected.items():
        path = f"assets/salts_animal_farm/textures/entity/{skin}_sick.png"
        data = jar.read(path)
        assert struct.unpack(">II", data[16:24]) == (64, height), (jar.filename, path)
        if modern:
            assert data == (ROOT / "shared" / path).read_bytes(), (jar.filename, path)


results = []
for game in sorted((ROOT / "versions").iterdir()):
    for loader in ("fabric", "forge", "neoforge"):
        if not (game / loader / "src/main").is_dir():
            continue
        jar_path = installable_jar(game, loader, VERSION)
        with zipfile.ZipFile(jar_path) as jar:
            assert not any(name.endswith("ClientMixinSmoke.class") for name in jar.namelist()), "Test harness leaked into a release jar"
            mixins = json.loads(jar.read("salts_animal_farm.mixins.json"))
            assert "client.SheepCoatMixin" in mixins["client"] and "ShelteredMovementMixin" in mixins["mixins"]
            assert PACKAGE + "entity/FarmComfortMemory.class" in jar.namelist()
            assert PACKAGE + "entity/FarmAnimalComfortResultCache.class" not in jar.namelist()
            check_skins(jar, game.name)
            assert PACKAGE + "client/FarmScaredSounds.class" in jar.namelist(), jar_path
            assert PACKAGE + "network/ScaredSoundPayload.class" in jar.namelist(), jar_path
            sounds = json.loads(jar.read("assets/salts_animal_farm/sounds.json"))
            subtitles = json.loads(jar.read("assets/salts_animal_farm/lang/en_us.json"))
            for species in ("pig", "cow", "chicken", "rabbit", "sheep"):
                voice = sounds[f"scared.{species}"]
                assert voice["subtitle"] in subtitles, (jar_path, species)
                event = "sheep.ambient" if species == "sheep" else f"{species}.hurt"
                if species == "pig" and game.name.startswith("26."):
                    event = "pig_mini.hurt"
                assert voice["sounds"] == [{"name": "minecraft:entity." + event, "type": "event"}], jar_path
            assert "client.ClientDisconnectMixin" in mixins["client"], jar_path
            hook = jar.read(PACKAGE + "mixin/client/ClientDisconnectMixin.class")
            if loader == "fabric" and game.name in ("1.20.1", "1.21.1", "1.21.11"):
                owner = "net/minecraft/class_634" if game.name == "1.20.1" else "net/minecraft/class_8673"
                method = "method_10839"
            else:
                owner = "net/minecraft/client/multiplayer/" + ("ClientPacketListener" if game.name == "1.20.1" else "ClientCommonPacketListenerImpl")
                method = "onDisconnect"
            assert owner.encode() in hook and method.encode() in hook, (jar_path, owner, method)
            assert b"onDisconnect" not in jar.read(PACKAGE + "mixin/client/ClientTagsMixin.class"), jar_path
            assert PACKAGE + "entity/FarmAnimalInspection.class" in jar.namelist(), jar_path
            assert PACKAGE + "client/FarmTeardropProvider.class" in jar.namelist(), jar_path
            for mood in ("happy", "sad"):
                name = f"animal_{mood}_particles"
                path = f"assets/salts_animal_farm/textures/particle/salts_animal_farm/{name}.png"
                assert jar.read(path) == (ROOT / "shared" / path).read_bytes(), (jar_path, path)
                particle = json.loads(jar.read(f"assets/salts_animal_farm/particles/{name}.json"))
                assert particle["textures"] == [f"salts_animal_farm:{name}"], (jar_path, name)
            if loader == "fabric":
                metadata = json.loads(jar.read("fabric.mod.json"))
                assert "Magex.ya" in metadata["description"], jar_path
                assert metadata["version"] == VERSION, jar_path
                expected = "26.4.*" if game.name == "26.4.1" else game.name
                assert metadata["depends"]["minecraft"] == expected, jar_path
                assert metadata["entrypoints"]["modmenu"] == ["org.betterLostItems.salts_animal_farm.fabric.SaltsAnimalFarmModMenu"], jar_path
                assert "modmenu" not in metadata["depends"], "Mod Menu must remain optional"
                assert PACKAGE + "fabric/SaltsAnimalFarmModMenu.class" in jar.namelist(), jar_path
            else:
                descriptor = "META-INF/mods.toml" if loader == "forge" else "META-INF/neoforge.mods.toml"
                metadata = jar.read(descriptor).decode("utf-8")
                assert "Magex.ya" in metadata, jar_path
                if game.name == "26.4.1":
                    assert 'versionRange = "[26.4,26.5)"' in metadata, jar_path
                    assert 'versionRange = "[26.4.0.34-beta,26.5)"' in metadata, jar_path
                    assert 'iconFile = "icon.png"' in metadata and "icon.png" in jar.namelist(), jar_path
                else:
                    assert f'versionRange = "[{game.name}]"' in metadata, jar_path
                client = jar.read(PACKAGE + "neoforge/SaltsAnimalFarmNeoForgeClient.class")
                factory = b"ConfigScreenHandler$ConfigScreenFactory" if loader == "forge" else b"IConfigScreenFactory"
                assert factory in client and b"SaltsAnimalFarmConfigScreen" in client, jar_path
        results.append({"target": f"{game.name}:{loader}", "passed": True, "jar": str(jar_path.relative_to(ROOT))})
        print("PASS", results[-1]["target"])
assert len(results) == 14, results
(ROOT / "build/report-fixes-artifacts.json").write_text(json.dumps(results, indent=2), encoding="utf-8")

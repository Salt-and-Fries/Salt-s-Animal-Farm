"""Check all installable jars for the report fixes, including remapped client hooks."""
import json
from pathlib import Path
import re
import zipfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = re.search(r"^mod_version=(.+)$", (ROOT / "gradle.properties").read_text(), re.M).group(1).strip()
PACKAGE = "org/betterLostItems/salts_animal_farm/"
results = []
for game in sorted((ROOT / "versions").iterdir()):
    for loader in ("fabric", "forge", "neoforge"):
        if not (game / loader / "src/main").is_dir():
            continue
        jars = list((game / loader / "build/libs").glob(f"*-{VERSION}.jar"))
        assert len(jars) == 1, (game.name, loader, jars)
        with zipfile.ZipFile(jars[0]) as jar:
            assert not any(name.endswith("ClientMixinSmoke.class") for name in jar.namelist()), "Test harness leaked into a release jar"
            mixins = json.loads(jar.read("salts_animal_farm.mixins.json"))
            assert "client.ClientDisconnectMixin" in mixins["client"], jars[0]
            hook = jar.read(PACKAGE + "mixin/client/ClientDisconnectMixin.class")
            if loader == "fabric" and game.name in ("1.20.1", "1.21.1", "1.21.11"):
                owner = "net/minecraft/class_634" if game.name == "1.20.1" else "net/minecraft/class_8673"
                method = "method_10839"
            else:
                owner = "net/minecraft/client/multiplayer/" + ("ClientPacketListener" if game.name == "1.20.1" else "ClientCommonPacketListenerImpl")
                method = "onDisconnect"
            assert owner.encode() in hook and method.encode() in hook, (jars[0], owner, method)
            assert b"onDisconnect" not in jar.read(PACKAGE + "mixin/client/ClientTagsMixin.class"), jars[0]
            assert PACKAGE + "entity/FarmAnimalInspection.class" in jar.namelist(), jars[0]
            assert PACKAGE + "client/FarmTeardropProvider.class" in jar.namelist(), jars[0]
            for mood in ("happy", "sad"):
                name = f"animal_{mood}_particles"
                path = f"assets/salts_animal_farm/textures/particle/salts_animal_farm/{name}.png"
                assert jar.read(path) == (ROOT / "shared" / path).read_bytes(), (jars[0], path)
                particle = json.loads(jar.read(f"assets/salts_animal_farm/particles/{name}.json"))
                assert particle["textures"] == [f"salts_animal_farm:{name}"], (jars[0], name)
            if loader == "fabric":
                metadata = json.loads(jar.read("fabric.mod.json"))
                assert metadata["version"] == VERSION, jars[0]
                assert metadata["entrypoints"]["modmenu"] == ["org.betterLostItems.salts_animal_farm.fabric.SaltsAnimalFarmModMenu"], jars[0]
                assert "modmenu" not in metadata["depends"], "Mod Menu must remain optional"
                assert PACKAGE + "fabric/SaltsAnimalFarmModMenu.class" in jar.namelist(), jars[0]
            else:
                client = jar.read(PACKAGE + "neoforge/SaltsAnimalFarmNeoForgeClient.class")
                factory = b"ConfigScreenHandler$ConfigScreenFactory" if loader == "forge" else b"IConfigScreenFactory"
                assert factory in client and b"SaltsAnimalFarmConfigScreen" in client, jars[0]
        results.append({"target": f"{game.name}:{loader}", "passed": True, "jar": str(jars[0].relative_to(ROOT))})
        print("PASS", results[-1]["target"])
assert len(results) == 12, results
(ROOT / "build/report-fixes-artifacts.json").write_text(json.dumps(results, indent=2), encoding="utf-8")

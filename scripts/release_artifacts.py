"""Map concrete Gradle targets to the jars distributed to players."""


def minecraft_label(target):
    return "26.4.x" if target == "26.4.1" else target


def installable_jar(game, loader, version):
    # A previous patch-only build can still be present in build/libs.
    name = {"fabric": "Fabric", "forge": "Forge", "neoforge": "NeoForge"}[loader]
    jar = game / loader / "build/libs" / f"salts_animal_farm-{minecraft_label(game.name)}-{name}-{version}.jar"
    if not jar.is_file():
        raise SystemExit(f"Build {game.name}:{loader} first. Missing {jar}")
    return jar

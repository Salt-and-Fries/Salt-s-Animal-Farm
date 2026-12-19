"""Package the installable jars for the version in gradle.properties."""
import hashlib
import json
from pathlib import Path
import re
import zipfile

ROOT = Path(__file__).resolve().parents[1]
version = re.search(r"^mod_version=(.+)$", (ROOT / "gradle.properties").read_text(), re.M).group(1).strip()
artifacts = []
for game in sorted((ROOT / "versions").iterdir()):
    for loader in ("fabric", "forge", "neoforge"):
        if not (game / loader / "src/main").is_dir():
            continue
        paths = list((game / loader / "build/libs").glob(f"*-{version}.jar"))
        if len(paths) != 1:
            raise SystemExit(f"Build {game.name}:{loader} first; expected one {version} installable jar, got {paths}")
        jar = paths[0]
        with zipfile.ZipFile(jar) as contents:
            metadata = "fabric.mod.json" if loader == "fabric" else "META-INF/mods.toml" if loader == "forge" else "META-INF/neoforge.mods.toml"
            text = contents.read(metadata).decode()
            if loader == "fabric":
                assert json.loads(text)["version"] == version, jar
            else:
                assert re.search(r'version\s*=\s*"' + re.escape(version) + r'"', text), jar
            assert any(name.endswith("FarmWorkScheduler.class") for name in contents.namelist()), jar
        artifacts.append({"minecraft": game.name, "loader": loader, "path": jar,
                          "sha256": hashlib.sha256(jar.read_bytes()).hexdigest(), "bytes": jar.stat().st_size})
assert len(artifacts) == 14, artifacts
output = ROOT / "build" / f"Salts-Animal-Farm-{version}-all-versions.zip"
manifest = {"mod_version": version, "artifacts": [{**entry, "path": entry["path"].name} for entry in artifacts]}
with zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED) as bundle:
    for entry in artifacts:
        bundle.write(entry["path"], f'{entry["minecraft"]}/{entry["loader"]}/{entry["path"].name}')
    bundle.writestr("manifest.json", json.dumps(manifest, indent=2))
    bundle.write(ROOT / "README.md", "README.md")
    validation = ROOT / "build" / f"optimization-{version}-validation.json"
    if validation.exists(): bundle.write(validation, "validation.json")
    report_validation = ROOT / "build" / "report-fixes-validation.json"
    if report_validation.exists():
        report = json.loads(report_validation.read_text(encoding="utf-8"))
        targets = {f'{entry["minecraft"]}:{entry["loader"]}' for entry in artifacts}
        if report.get("mod_version") == version and {item["target"] for item in report.get("server_runtime", [])} == targets:
            bundle.write(report_validation, "report-fixes-validation.json")
    bundle.writestr("INSTALL.txt", "Install ONE jar matching your Minecraft version and loader. Fabric also needs the matching Fabric API.\n"
                    f"Use mod {version} on both server and client for the state/debug protocol.\n"
                    "Do not install the entire ZIP or multiple variants together. Back up worlds before upgrading.\n")
(ROOT / "build" / f"release-{version}-manifest.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")
print(f"Packaged {len(artifacts)} verified jars: {output}")

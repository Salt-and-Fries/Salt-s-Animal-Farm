"""Exercise each Minecraft/loader target in an isolated dedicated server world."""

import argparse
import json
import importlib.util
import re
import os
from pathlib import Path
import queue
import shutil
import subprocess
import threading
import time
import uuid


ROOT = Path(__file__).resolve().parents[1]
ANIMALS = ("cow", "mooshroom", "pig", "sheep", "chicken", "rabbit")


def targets():
    return sorted(
        f"{version.name}:{loader.name}"
        for version in (ROOT / "versions").iterdir() if version.is_dir()
        for loader in version.iterdir()
        if loader.name in {"fabric", "forge", "neoforge"}
        and (loader / "src/main").is_dir()
    )


def verify(target, run_id, timeout, optimization=False, stress_animals=8, report_fixes=False, comfort=False, weather=False):
    version, loader = target.split(":")
    directory = ROOT / "build/compatibility-smoke" / run_id / version / loader
    directory.mkdir(parents=True)
    # Reuse the development server's existing EULA choice for this target.
    existing_eula = ROOT / "versions" / version / loader / "runs" / version / loader / "server/eula.txt"
    if existing_eula.exists():
        shutil.copyfile(existing_eula, directory / "eula.txt")
    (directory / "server.properties").write_text(
        "online-mode=false\nserver-ip=127.0.0.1\nserver-port=0\n"
        "level-type=minecraft:flat\ngenerate-structures=false\n"
        'generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},'
        '{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],'
        '"biome":"minecraft:plains"}\n'
        "view-distance=2\nsimulation-distance=2\nmax-players=1\n"
        "level-seed=1\nlevel-name=smoke-world\nsync-chunk-writes=false\npause-when-empty-seconds=0\n",
        encoding="utf-8",
    )
    config = directory / "config"
    config.mkdir()
    (config / "salts_animal_farm.json").write_text(json.dumps({
        "preset": "custom",
        "minimumWeight": 0,
        "maximumWeight": 8,
        "allowNonBredAnimalsToBecomeSick": True,
        "Farm Animals": [f"minecraft:{animal}" for animal in ANIMALS if animal != "chicken"]
                        + ["#minecraft:fall_damage_immune"],
        "comfortTaskAverageDelayTicks": 12000,
        "comfortTaskDelayJitterTicks": 0,
        **({"enable_detailed_debug_information": True, "enableRainBehavior": True,
            "comfortSearchRadius": 8, "comfortVerticalSearch": 4, "comfortMemoryRadius": 24,
            "comfortMaxTaskTicks": 600, "comfortTaskReachTimeoutTicks": 200, "comfortMoveSpeed": 1.0,
            "comfortPathfindingBudgetPerTick": 8, "comfortMaxPathChecksPerSearch": 12} if comfort or weather else {}),
        **({"enableRainBehavior": True, "comfortPathfindingBudgetPerTick": 8,
            "comfortSearchRadius": 12, "comfortVerticalSearch": 4,
            "comfortMaxTaskTicks": 600, "comfortTaskReachTimeoutTicks": 200, "comfortMoveSpeed": 1.0,
            "hostileScanIntervalTicks": 40, "hostileScareRadius": 16} if optimization else {}),
    }), encoding="utf-8")
    wrapper = "gradlew.bat" if os.name == "nt" else "./gradlew"
    command = [wrapper, f":{target}:runServer", "--console=plain", "--no-daemon",
               "--init-script", str(ROOT / "scripts/compatibility-smoke.init.gradle"),
               f"-PcompatibilitySmokeId={run_id}"]
    process = subprocess.Popen(
        command, cwd=ROOT, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace",
        creationflags=subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0,
    )
    lines = queue.Queue()
    log_path = directory / "console.log"

    def read_output():
        with log_path.open("w", encoding="utf-8") as log:
            for line in process.stdout:
                log.write(line)
                log.flush()
                lines.put(line)

    reader = threading.Thread(target=read_output, daemon=True)
    reader.start()

    def send(commands):
        for command in commands:
            if version in ("1.20.1", "1.21.1"):
                command = command.replace("gamerule minecraft:spawn_mobs", "gamerule doMobSpawning")
            if command.startswith("SAF_CONFIG_EDIT "):
                file = config / "salts_animal_farm.json"
                changes = json.loads(command.removeprefix("SAF_CONFIG_EDIT "))
                if changes is None:
                    file.write_text("{broken json", encoding="utf-8")
                else:
                    values = json.loads(file.read_text(encoding="utf-8"))
                    values.update(changes)
                    file.write_text(json.dumps(values), encoding="utf-8")
                continue
            process.stdin.write(command + "\n")
        process.stdin.flush()

    expected = {f"SAF_SMOKE_ANIMAL_{i}_OK" for i in range(len(ANIMALS))}
    expected.update({"SAF_SMOKE_SICK_WEIGHT_OK", "SAF_SMOKE_SICK_LOOT_OK",
                     "SAF_SMOKE_WEIGHTED_LOOT_OK", "SAF_SMOKE_COMPLETE"})
    phases = []
    phase_index = 0

    # Wait for the server to finish each batch before timing the next one. New
    # chunks can take several seconds to load on a busy build machine.
    def send_phase(prefix=()):
        nonlocal phase_index, phase_at
        commands = [*prefix, *phases[phase_index][1]]
        phase_index += 1
        phase_at = None
        if phase_index < len(phases):
            commands.append(f"say SAF_PHASE_READY_{phase_index}")
        send(commands)

    phase_at = None
    performance = []
    if optimization or comfort or weather:
        suite = "weather" if weather else "comfort" if comfort else "optimization"
        spec = importlib.util.spec_from_file_location(suite, ROOT / f"scripts/{suite}-scenarios.py")
        scenario = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(scenario)
        phases = scenario.timeline() if comfort or weather else scenario.timeline(stress_animals)
        expected.update(scenario.EXPECTED)
        if report_fixes:
            # Add reload/debug regressions after the existing behavior and budget checks.
            original_stop = phases.pop()
            phases.extend([
                (original_stop[0], [
                    'SAF_CONFIG_EDIT ' + json.dumps({"enable_detailed_debug_information": True,
                                                    "Farm Animals": [f"minecraft:{animal}" for animal in ANIMALS]}),
                    "animalfarm reload",
                    'summon minecraft:bee 0 -60 0 {Tags:["saf_report_bee"],PersistenceRequired:1b}',
                    'summon minecraft:axolotl 0 -60 2 {Tags:["saf_report_axolotl"],PersistenceRequired:1b}',
                    'summon minecraft:cow 0 -60 -8 {Tags:["saf_report_cow"],PersistenceRequired:1b}',
                    'execute positioned 0 -60 22 run animalfarm task shade 8',
                ]),
                (3, [
                    'execute if entity @e[tag=saf_report_bee] if entity @e[tag=saf_report_axolotl] unless entity @e[tag=saf_report_bee,nbt={SaltsAnimalFarm:{}}] unless entity @e[tag=saf_report_axolotl,nbt={SaltsAnimalFarm:{}}] run say SAF_REPORT_UNMANAGED_OK',
                    'SAF_CONFIG_EDIT {"enable_detailed_debug_information": false}',
                    "animalfarm reload", "say SAF_REPORT_LOGGING_DISABLED",
                ]),
                (1, ['SAF_CONFIG_EDIT null', "animalfarm reload", "say SAF_REPORT_INVALID_RELOAD_CHECKED"]),
                (1, original_stop[1]),
            ])
            expected.update({"SAF_REPORT_UNMANAGED_OK", "SAF_REPORT_LOGGING_DISABLED", "SAF_REPORT_INVALID_RELOAD_CHECKED"})
    observed = set()
    invalid_entries = []
    started = False
    isolated_world = False
    check_at = None
    deadline = time.monotonic() + timeout
    timed_out = False
    try:
        while process.poll() is None or not lines.empty():
            if time.monotonic() > deadline:
                timed_out = True
                break
            if phase_at is not None and time.monotonic() >= phase_at:
                send_phase()
            if check_at is not None and time.monotonic() >= check_at:
                check_at = None
                checks = [
                    f'execute if entity @e[tag=saf_smoke_{i},nbt={{SaltsAnimalFarm:{{Weight:4}}}}] run say SAF_SMOKE_ANIMAL_{i}_OK'
                    for i in range(len(ANIMALS))
                ]
                count_key = "Count" if version == "1.20.1" else "count"
                checks.extend([
                    'execute if entity @e[tag=saf_smoke_sick,nbt={SaltsAnimalFarm:{Weight:0}}] run say SAF_SMOKE_SICK_WEIGHT_OK',
                    "kill @e[type=item]",
                    "kill @e[type=experience_orb]",
                    "kill @e[tag=saf_smoke_sick]",
                    "execute unless entity @e[type=item] unless entity @e[type=experience_orb] run say SAF_SMOKE_SICK_LOOT_OK",
                    "kill @e[tag=saf_smoke_2]",
                    "scoreboard objectives add saf_smoke dummy",
                    "scoreboard players set total saf_smoke 0",
                    f"execute as @e[type=item] store result score @s saf_smoke run data get entity @s Item.{count_key}",
                    "execute as @e[type=item] run scoreboard players operation total saf_smoke += @s saf_smoke",
                    "execute if score total saf_smoke matches 4..12 run say SAF_SMOKE_WEIGHTED_LOOT_OK",
                    "save-all flush",
                    "say SAF_SMOKE_COMPLETE",
                    "stop",
                ])
                if phases:
                    send_phase(checks[:-3])
                else:
                    send(checks)
            try:
                line = lines.get(timeout=0.2)
            except queue.Empty:
                continue
            observed.update(marker for marker in expected if marker in line)
            if "Farm work:" in line and "peakCandidates=" in line:
                performance.append({key: int(value) for key, value in re.findall(r"(pending|candidates|paths|emergencyPaths|peakCandidates|peakOccupancy|peakPaths|peakEmergencyPaths|maxSliceMicros)=(\d+)", line)})
            if "Ignoring invalid config list entry" in line:
                invalid_entries.append(line.strip())
            isolated_world |= 'Preparing level "smoke-world"' in line
            if not started and 'Done (' in line and 'For help' in line:
                started = True
                if not isolated_world:
                    send(["stop"])
                    continue
                summons = ["forceload add -16 -16 32 16"]
                for i, animal in enumerate(ANIMALS):
                    summons.append(
                        f'summon minecraft:{animal} {i * 3} -60 0 '
                        f'{{Tags:["saf_smoke_{i}"],PersistenceRequired:1b,'
                        'SaltsAnimalFarm:{Weight:4,Bred:1b,CanBecomeSick:1b}}'
                    )
                summons.append(
                    'summon minecraft:chicken 0 -60 6 '
                    '{Tags:["saf_smoke_sick"],PersistenceRequired:1b,'
                    'SaltsAnimalFarm:{Weight:0,Bred:1b,CanBecomeSick:1b}}'
                )
                send([*summons, "say SAF_SUMMONS_READY"])
            if "SAF_SUMMONS_READY" in line:
                check_at = time.monotonic() + 3
            if 0 < phase_index < len(phases) and f"SAF_PHASE_READY_{phase_index}" in line:
                phase_at = time.monotonic() + phases[phase_index][0]
    finally:
        if process.poll() is None:
            try:
                send(["stop"])
                process.wait(timeout=20)
            except (OSError, subprocess.TimeoutExpired):
                if os.name == "nt":
                    subprocess.run(["taskkill", "/PID", str(process.pid), "/T", "/F"],
                                   capture_output=True, creationflags=subprocess.CREATE_NO_WINDOW)
                else:
                    process.kill()
                process.wait(timeout=10)
        reader.join(timeout=5)
    missing = sorted(expected - observed)
    budgets_valid = not optimization or (bool(performance)
        and all(sample["peakCandidates"] <= 4096 and sample.get("peakOccupancy", 0) <= 8192 and sample["peakPaths"] <= 8 and sample["peakEmergencyPaths"] <= 4 for sample in performance)
        and any(sample["peakPaths"] > 0 for sample in performance)
        and any(sample["peakEmergencyPaths"] > 0 for sample in performance)
        and any(sample.get("peakOccupancy", 0) > 0 for sample in performance))
    result = {"target": target, "optimization": optimization, "performance_samples": performance, "budgets_valid": budgets_valid, "passed": isolated_world and not timed_out and not missing and budgets_valid
              and not invalid_entries and process.returncode == 0,
              "isolated_world": isolated_world,
              "invalid_config_entries": invalid_entries,
              "exit_code": process.returncode, "timed_out": timed_out,
              "missing_checks": missing, "log": str(log_path)}
    if weather:
        result["weather_routes"] = scenario.route_checks(log_path.read_text(encoding="utf-8"))
        result["passed"] &= all(result["weather_routes"].values())
        result["budgets_valid"] = bool(performance) and all(
            sample["peakPaths"] <= 8 and sample["peakCandidates"] <= 4096
            and sample["peakOccupancy"] <= 8192 for sample in performance)
        result["passed"] &= result["budgets_valid"]
    if comfort:
        result["comfort_routes"] = scenario.route_checks(log_path.read_text(encoding="utf-8"))
        result["passed"] &= all(result["comfort_routes"].values())
    if report_fixes:
        output = log_path.read_text(encoding="utf-8")
        live_output = (directory / "logs/latest.log").read_text(encoding="utf-8")
        disabled = live_output.find("SAF_REPORT_LOGGING_DISABLED")
        result["report_fixes"] = {
            "enabled_reload": "Reloaded Salt's Animal Farm config. Detailed logging: true" in output,
            "disabled_reload": "Reloaded Salt's Animal Farm config. Detailed logging: false" in output,
            "invalid_reload_kept_settings": "current settings kept" in output,
            "logging_stopped": disabled >= 0 and "[AnimalComfort]" not in live_output[disabled:],
            "no_unmanaged_diagnostics": not re.search(r"\[AnimalComfort\] (?:bee|axolotl)#", live_output),
            "logging_exercised": "[AnimalComfort]" in live_output[:disabled],
        }
        result["passed"] &= all(result["report_fixes"].values())
    print(f"{'PASS' if result['passed'] else 'FAIL'} {target}", flush=True)
    if not result["passed"]:
        print(json.dumps(result, indent=2), flush=True)
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--target", action="append", choices=targets(),
                        help="Version:loader to check; repeat to select several. Defaults to all.")
    parser.add_argument("--timeout", type=int, default=300,
                        help="Maximum seconds per target, including Gradle preparation.")
    parser.add_argument("--optimization", action="store_true", help="Also exercise deferred tasks, navigation budgets, rain, and unmanaged persistence.")
    parser.add_argument("--report-fixes", action="store_true", help="Also check logging, unmanaged animals, and live config reloads (implies --optimization).")
    parser.add_argument("--stress-animals", type=int, default=8, choices=range(8, 257), metavar="8..256", help="Animals in the optimization scenario (default 8).")
    parser.add_argument("--comfort", action="store_true",
                        help="Exercise memory, exploration, physical completion and blocked destinations.")
    parser.add_argument("--weather", action="store_true",
                        help="Exercise shelter, rain exposure, dry paths and biome exemptions.")
    args = parser.parse_args()
    if args.comfort or args.weather:
        if (args.comfort and args.weather) or args.optimization or args.report_fixes:
            parser.error("--comfort and --weather are separate scenarios")
    run_id = time.strftime("%Y%m%d-%H%M%S-") + uuid.uuid4().hex[:6]
    results = []
    try:
        for target in args.target or targets():
            print(f"Checking {target}...", flush=True)
            results.append(verify(target, run_id, args.timeout, args.optimization or args.report_fixes, args.stress_animals, args.report_fixes, args.comfort, args.weather))
    finally:
        report = ROOT / "build/compatibility-smoke" / run_id / "report.json"
        report.parent.mkdir(parents=True, exist_ok=True)
        report.write_text(json.dumps(results, indent=2), encoding="utf-8")
        print(f"Report: {report}", flush=True)
    return 0 if results and all(result["passed"] for result in results) else 1


if __name__ == "__main__":
    raise SystemExit(main())

"""Collect successful report-fix checks before packaging a release."""
import argparse
from datetime import datetime, timezone
import json
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("server_report", type=Path)
args = parser.parse_args()
version = re.search(r"^mod_version=(.+)$", (ROOT / "gradle.properties").read_text(), re.M).group(1).strip()


def successful_log(name):
    text = (ROOT / "build" / name).read_text(encoding="utf-8")
    assert "BUILD SUCCESSFUL" in text and "BUILD FAILED" not in text, name
    return text


def regressions(text, marker):
    result = {}
    target = None
    for line in text.splitlines():
        task = re.match(r"> Task :([^:]+):common:", line)
        if task:
            target = task.group(1)
        passed = re.search(marker + r" assertions=(\d+)", line)
        if passed:
            assert target is not None
            result[target] = int(passed.group(1))
    assert len(result) == 7, result
    return result


successful_log("report-fixes-build.log")
owners = regressions(successful_log("report-fixes-owner-reload-regression.log"), "SAF_REPORT_REGRESSION_PASS")
optimization = regressions(successful_log("report-fixes-regression.log"), "SAF_OPTIMIZATION_REGRESSION_PASS")
clients = {}
for suffix, menu in (("", "true"), ("-no-modmenu", "false")):
    text = successful_log(f"report-fixes-clients{suffix}.log")
    assert text.count(f"SAF_CLIENT_MIXIN_SMOKE_PASS modmenu={menu}") == 7
    clients[f"modmenu_{menu}"] = re.findall(r"> Task :([^:]+):fabric:runClient\s", text)
    assert set(clients[f"modmenu_{menu}"]) == set(owners)
reporter = successful_log("report-fixes-reporter-client.log")
assert "fabricloader 0.20.1" in reporter and "SAF_CLIENT_MIXIN_SMOKE_PASS modmenu=true" in reporter
servers = json.loads(args.server_report.read_text(encoding="utf-8"))
assert len(servers) == 14 and all(row["passed"] and all(row["report_fixes"].values()) for row in servers), servers
for row in servers:
    row["log"] = str(Path(row["log"]).relative_to(ROOT))
artifacts = json.loads((ROOT / "build/report-fixes-artifacts.json").read_text(encoding="utf-8"))
assert len(artifacts) == 14 and all(row["passed"] for row in artifacts)
assert {row["target"] for row in servers} == {row["target"] for row in artifacts}
report = {
    "mod_version": version,
    "validated_at": datetime.now(timezone.utc).isoformat(),
    "all_builds_passed": True,
    "client_owner_and_reload_assertions": owners,
    "optimization_assertions": optimization,
    "fabric_client_prelaunch": clients,
    "reporter_minecraft_1_21_1_fabric_loader_0_20_1_passed": True,
    "server_runtime": servers,
    "packaged_artifact_checks": artifacts,
}
output = ROOT / "build/report-fixes-validation.json"
output.write_text(json.dumps(report, indent=2), encoding="utf-8")
print(f"Validated {version}: {len(artifacts)} builds, {len(servers)} server runs, {sum(map(len, clients.values()))} Fabric client prelaunch runs, and {len(owners)} version regression suites.")
print(output)

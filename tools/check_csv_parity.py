#!/usr/bin/env python3
"""Compare the Linux, Windows and macOS campaign artifacts for one revision."""
import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath

from run_campaign import logical_name


SYSTEMS = ("Linux", "Windows", "macOS")
CONFIGURATION_KEYS = (
    "source_commit",
    "production_source_tree",
    "seeds",
    "requests_for_nonfixed_scenarios",
    "fixed_scenario_duration_seconds",
    "monitor_start_phase",
    "counts",
    "total_runs",
)


def read_artifact(directory):
    manifest = json.loads((directory / "manifest.json").read_text(encoding="utf-8"))
    hashes = {}
    for name, expected in manifest["csv_sha256"].items():
        # Windows records relative paths with backslashes in its manifest.
        path = PurePosixPath(name.replace("\\", "/"))
        if len(path.parts) != 2 or path.parts[0] not in manifest["counts"]:
            raise ValueError(f"{directory}: unexpected CSV path {name}")
        key = str(path.with_name(logical_name(path)))
        digest = hashlib.sha256((directory / path).read_bytes()).hexdigest()
        if digest != expected:
            raise ValueError(f"{directory}: manifest hash mismatch for {key}")
        if key in hashes:
            raise ValueError(f"{directory}: duplicate CSV for {key}")
        hashes[key] = digest
    if not hashes:
        raise ValueError(f"{directory}: empty campaign manifest")
    return manifest, hashes


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("artifacts", type=Path)
    args = parser.parse_args()
    baseline, baseline_hashes = read_artifact(args.artifacts / "csv-parity-Linux")
    print(f"Revision {baseline['source_commit']} ({baseline['total_runs']} runs per platform)")
    for system in SYSTEMS:
        manifest, hashes = read_artifact(args.artifacts / f"csv-parity-{system}")
        changed = [key for key in CONFIGURATION_KEYS if manifest[key] != baseline[key]]
        if changed:
            raise SystemExit(f"{system}: campaign differs in {', '.join(changed)}")
        differences = sorted(key for key in hashes.keys() | baseline_hashes.keys()
                             if hashes.get(key) != baseline_hashes.get(key))
        if differences:
            raise SystemExit(f"{system}: CSV contents or filenames differ for {', '.join(differences)}")
        print(f"{system}: {manifest['machine']['os']} ({manifest['machine']['architecture']})")
        print(manifest["machine"]["java"])
    for key, digest in sorted(baseline_hashes.items()):
        print(f"{digest}  {key}")
    print(f"All {len(baseline_hashes)} CSVs match byte-for-byte across the three platforms.")


if __name__ == "__main__":
    main()

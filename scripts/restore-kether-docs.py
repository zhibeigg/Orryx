"""Prepare a verified stable Release attachment for the regular Pages validator."""

import hashlib
import json
import re
import subprocess
import sys
import tarfile
from pathlib import Path


def history(path):
    return subprocess.check_output(["git", "show", f"origin/kether-docs:{path}"])


def restore(archive, version, commit, output):
    if not re.fullmatch(r"\d+\.\d+\.\d+", version) or not re.fullmatch(r"[0-9a-f]{40}", commit):
        raise ValueError("Invalid release version or commit")
    prefix = f"kether/releases/{version}/{commit}"
    pointer = "kether/channels/stable.json"
    registry = "kether/contracts/kether-registry-v4.schema.json"
    aliases = {
        "kether/actions-schema.json": "actions-schema.json",
        "kether/kether-registry.json": "kether-registry.json",
        "kether/latest.md": "docs.md",
        f"kether/versions/{version}.md": "docs.md",
    }
    allowed = {
        "index.html", ".nojekyll", pointer, "kether/manifest.json", *aliases,
        registry, "kether/contracts/actions-schema-v3.schema.json",
        "kether/contracts/channel-manifest-v1.schema.json",
        "kether/contracts/release-manifest-v1.schema.json",
    }
    allowed.update(f"{prefix}/{name}" for name in (
        "manifest.json", "checksums.json", "changes.json", "docs.md",
        "actions-schema.json", "actions-schema.schema.json",
        "kether-registry.json", "kether-registry.schema.json",
    ))
    files = {}
    remaining = 64 * 1024 * 1024
    with tarfile.open(archive, "r:gz") as bundle:
        for member in bundle:
            if member.isdir():
                continue
            name = member.name.removeprefix("./")
            if not member.isfile() or name not in allowed or name in files:
                raise ValueError(f"Unexpected archive entry: {name}")
            remaining -= member.size
            if member.size < 0 or remaining < 0:
                raise ValueError("Archive exceeds the documentation size limit")
            files[name] = bundle.extractfile(member).read()
    if files.keys() != allowed:
        raise ValueError(f"Missing documentation files: {sorted(allowed - files.keys())}")

    channel = json.loads(files[pointer])
    release_id = f"Orryx@{version}+{commit}"
    if (channel["channel"] != "stable" or channel["releaseId"] != release_id
            or channel["releaseManifest"] != f"/Orryx/{prefix}/manifest.json"
            or channel["commit"] != commit or channel["pluginVersion"] != version):
        raise ValueError("Stable pointer does not match the release tag")
    manifest = json.loads(files[f"{prefix}/manifest.json"])
    if json.loads(history(pointer))["releaseId"] not in (release_id, manifest.get("previousReleaseId")):
        raise ValueError("The stable channel has moved since this release was built")
    for alias, target in aliases.items():
        if files[alias] != files[f"{prefix}/{target}"]:
            raise ValueError(f"Legacy alias differs from release asset: {alias}")

    # The v2.55.132 archive also put its extended per-release input schema at
    # the global v4 URL. Only restore the known global copy, never the release.
    published = history(registry)
    if files[registry] != published:
        if (release_id != "Orryx@2.55.132+55573973d5454248eb6141a52c09685484ea32e9"
                or hashlib.sha256(published).hexdigest() != "269facff9ccef4304ead6cb5fe931fb30f83e016a68895922be2baa71575eb31"
                or hashlib.sha256(files[registry]).hexdigest() != "75cf4c69d2a1772707f4f2652c7361ca57a9efa1508f7defc6a1c3ca51956585"):
            raise ValueError("Unexpected change to the published registry contract")
        files[registry] = published

    output.mkdir(parents=True, exist_ok=False)
    for name, data in files.items():
        target = output / name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)


if __name__ == "__main__":
    archive, version, commit, destination = sys.argv[1:]
    restore(archive, version, commit, Path(destination))

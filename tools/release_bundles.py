"""Select release tasks and verify the staged Fabric and Quilt files."""

import hashlib
from pathlib import Path
import re
import sys


def tasks(version):
    match = re.fullmatch(r"(\d+)\.(\d+)\.(\d+)[-.\w+]*", version)
    if not match:
        raise ValueError("Invalid mod version")
    if tuple(map(int, match.groups())) >= (2, 0, 5):
        return ["releaseBundle", "quiltReleaseBundle"]
    return ["releaseBundle"]


def verify(root, version):
    directories = {"fabric": root / version}
    if "quiltReleaseBundle" in tasks(version):
        directories["quilt"] = root / "quilt" / version
    expected = {folder / f"warlockery-{loader}-{version}{suffix}.jar"
                for loader, folder in directories.items() for suffix in ("", "-sources")}
    jars = set(root.rglob("*.jar"))
    checksums = set(root.rglob("*.jar.sha256"))
    sidecars = {jar.with_suffix(".jar.sha256") for jar in expected}
    if jars != expected or checksums != sidecars:
        raise ValueError(f"Unexpected bundle contents: {(jars ^ expected) | (checksums ^ sidecars)}")
    for jar in sorted(jars):
        digest, name = jar.with_suffix(".jar.sha256").read_text().strip().split(maxsplit=1)
        if name.lstrip("*") != jar.name or hashlib.sha256(jar.read_bytes()).hexdigest() != digest.lower():
            raise ValueError(f"Checksum mismatch: {jar}")


if __name__ == "__main__":
    properties = Path("gradle.properties").read_text()
    version = re.search(r"^mod_version=(.+)$", properties, re.MULTILINE).group(1).strip()
    if sys.argv[1:] == ["tasks"]:
        print(*tasks(version))
    elif sys.argv[1:] == ["verify"]:
        verify(Path("release"), version)
        print(f"Verified {version} release JARs and checksums")
    else:
        raise SystemExit("Expected tasks or verify")

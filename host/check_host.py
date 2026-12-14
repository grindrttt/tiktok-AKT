"""Check the signed host APK's archive against the original APK and AKT assets."""
import argparse
from pathlib import Path
import re
import zipfile

from patch_apk import ICON_FILES, patch_manifest

SIGNATURE = re.compile(r"META-INF/(?:MANIFEST\.MF|[^/]+\.(?:SF|RSA|DSA|EC))", re.I)


def check(original, patched, icon, demo):
    with zipfile.ZipFile(original) as before, zipfile.ZipFile(patched) as after:
        old = {entry.filename: entry for entry in before.infolist()}
        new = {entry.filename: entry for entry in after.infolist()}
        if len(new) != len(after.infolist()):
            raise ValueError("Duplicate patched archive entries")
        expected_add = {name for name in set(new) - set(old) if not SIGNATURE.fullmatch(name)}
        dex_name = re.fullmatch(r"classes(\d+)\.dex", next(
            (name for name in expected_add if re.fullmatch(r"classes\d+\.dex", name)), ""))
        numbers = [int(match[1] or "1") for name in old if (match := re.fullmatch(r"classes(\d*)\.dex", name))]
        if not dex_name or int(dex_name[1]) != max(numbers) + 1:
            raise ValueError("Missing or unexpected AKT DEX")
        if expected_add != {dex_name[0], "assets/akt/icon.png", "assets/akt/demo.mp4"}:
            raise ValueError(f"Unexpected additions: {expected_add}")
        changed = {"AndroidManifest.xml", *ICON_FILES}
        reviewed = 0
        for name, entry in old.items():
            if name in changed or name == "stamp-cert-sha256" or SIGNATURE.fullmatch(name):
                continue
            current = new.get(name)
            if current is None or (entry.CRC, entry.file_size, entry.compress_type) != (
                    current.CRC, current.file_size, current.compress_type):
                raise ValueError(f"Unintended host file or compression change: {name}")
            reviewed += 1
        if after.read("AndroidManifest.xml") != patch_manifest(before.read("AndroidManifest.xml")):
            raise ValueError("Unexpected binary manifest")
        for name in (*ICON_FILES, "assets/akt/icon.png"):
            if after.read(name) != icon.read_bytes():
                raise ValueError(f"Unexpected icon: {name}")
        if after.read("assets/akt/demo.mp4") != demo.read_bytes():
            raise ValueError("Unexpected local demonstration video")
        if not after.read(dex_name[0]).startswith(b"dex\n"):
            raise ValueError("Invalid added DEX header")
        print(f"Checked {reviewed} retained entries and all intended changes; {dex_name[0]} added")


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    for key in ("original", "patched", "icon", "demo"):
        cli.add_argument(f"--{key}", type=Path, required=True)
    check(**vars(cli.parse_args()))

"""Produce an unsigned TikTok AKT archive from the pinned, user-supplied host."""
import argparse
import copy
import hashlib
from pathlib import Path
import re
import shutil
import struct
import zipfile

BASE_SHA256 = "aab40c29ee7686d49585be0cce5794c6514b8e9b30ba53e30f8dc48d6588dd48"
HOST_PACKAGE = "com.zhiliaoapp.musically"
HOST_SETTINGS = "com.ss.android.ugc.aweme.setting.ui.SettingContainerActivity"
HOST_MAIN = "com.ss.android.ugc.aweme.main.MainActivity"
BRAND = "TikTok AKT"
ANDROID = "http://schemas.android.com/apk/res/android"
U32 = 0xffffffff
UTF8 = 0x100
START = 0x0102
END = 0x0103
RES_MAP = 0x0180
VALUE_STRING = 3
VALUE_REF = 1
VALUE_BOOL = 0x12
HOST_ICON = 0x7f0e0002
RASTER_ICON = 0x7f0e0004
ICON_FILES = ("res/am/c.png", "res/an/c.png", "res/ao/c.png")
NAME = struct.Struct("<II")
ATTR = struct.Struct("<IIIHBBI")


def chunks(data, start):
    position = start
    while position < len(data):
        if len(data) - position < 8:
            raise ValueError("Incomplete Android XML chunk")
        kind, header, size = struct.unpack_from("<HHI", data, position)
        if header < 8 or size < header or position + size > len(data):
            raise ValueError("Invalid Android XML chunk size")
        yield kind, data[position:position + size]
        position += size


def integer(data, offset):
    return struct.unpack_from("<I", data, offset)[0]


def integers(data, offset, count):
    return list(struct.unpack_from(f"<{count}I", data, offset))


def u8_length(data, start):
    first = data[start]
    return (((first & 127) << 8) | data[start + 1], start + 2) if first & 128 else (first, start + 1)


def pack_u8_length(value):
    if not 0 <= value < 32768:
        raise ValueError("Invalid UTF-8 pool length")
    return bytes((0x80 | value >> 8, value & 255)) if value >= 128 else bytes((value,))


class StringPool:
    def __init__(self, data):
        _, self.header, size, n, styles, self.flags, first, style_start = struct.unpack_from("<HHIIIIII", data)
        if self.header != 28 or size != len(data):
            raise ValueError("Unsupported Android string pool")
        self.offsets = integers(data, self.header, n)
        self.style_offsets = integers(data, self.header + 4 * n, styles)
        self.payload = bytearray(data[first:style_start or size])
        self.styles = data[style_start:] if style_start else b""
        self.texts = [self.decode(offset) for offset in self.offsets]

    def decode(self, start):
        if self.flags & UTF8:
            _, position = u8_length(self.payload, start)
            size, position = u8_length(self.payload, position)
            return self.payload[position:position + size].decode("utf-8")
        size = struct.unpack_from("<H", self.payload, start)[0]
        start += 2
        if size & 0x8000:
            size = ((size & 0x7fff) << 16) | struct.unpack_from("<H", self.payload, start)[0]
            start += 2
        return self.payload[start:start + size * 2].decode("utf-16le")

    def index(self, text):
        try:
            return self.texts.index(text)
        except ValueError:
            self.offsets.append(len(self.payload))
            self.texts.append(text)
            utf16 = text.encode("utf-16le")
            units = len(utf16) // 2
            if self.flags & UTF8:
                encoded = text.encode("utf-8")
                self.payload.extend(pack_u8_length(units) + pack_u8_length(len(encoded)) + encoded + b"\0")
            else:
                self.payload.extend(struct.pack("<H", units) + utf16 + b"\0\0")
            return len(self.texts) - 1

    def encode(self):
        offsets = self.offsets + self.style_offsets
        position = self.header + 4 * len(offsets)
        payload = self.payload + bytes(-len(self.payload) % 4)
        style_start = position + len(payload) if self.styles else 0
        return struct.pack("<HHIIIIII", 1, self.header, position + len(payload) + len(self.styles),
                           len(self.offsets), len(self.style_offsets), self.flags & ~1, position, style_start
                           ) + struct.pack(f"<{len(offsets)}I", *offsets) + payload + self.styles


def node(kind, element, attributes=()):
    extension = NAME.pack(U32, element)
    if kind == START:
        extension += struct.pack("<HHHHHH", 20, 20, len(attributes), 0, 0, 0)
        extension += b"".join(ATTR.pack(*item) for item in attributes)
    return struct.pack("<HHIII", kind, 16, 16 + len(extension), 0, U32) + extension


def patch_manifest(data):
    kind, header, size = struct.unpack_from("<HHI", data)
    if (kind, header, size) != (3, 8, len(data)):
        raise ValueError("Unsupported APK manifest")
    items = list(chunks(data, header))
    if items[0][0] != 1 or items[1][0] != RES_MAP:
        raise ValueError("Missing APK manifest string pool or resource map")
    pool = StringPool(items[0][1])
    ids = integers(items[1][1], 8, (len(items[1][1]) - 8) // 4)
    attr_index = {value: index for index, value in enumerate(ids)}
    namespace = pool.texts.index(ANDROID)

    def android(id_value, label, dtype, value):
        index = attr_index[id_value]
        if pool.texts[index] != label:
            raise ValueError("Unexpected Android attribute name")
        return (namespace, index, value if dtype == VALUE_STRING else U32, 8, 0, dtype, value)

    def child(element, class_name, authority=None):
        attributes = [
            android(0x01010003, "name", VALUE_STRING, pool.index(class_name)),
            android(0x01010010, "exported", VALUE_BOOL, 0),
        ]
        if authority:
            attributes.append(android(0x01010018, "authorities", VALUE_STRING, pool.index(authority)))
        attributes.sort(key=lambda i: ids[i[1]])
        index = pool.index(element)
        return node(START, index, attributes) + node(END, index)

    if any("akt.studio.tiktok" in item for item in pool.texts):
        raise ValueError("The host already contains AKT components")
    for required in (HOST_PACKAGE, HOST_SETTINGS, HOST_MAIN):
        if required not in pool.texts:
            raise ValueError(f"Expected host manifest identifier missing: {required}")
    add = (
        child("provider", "akt.studio.tiktok.HostInstallProvider", HOST_PACKAGE + ".akt.entry")
        + child("activity", "akt.studio.tiktok.ModActivity")
        + child("activity", "akt.studio.tiktok.DemoActivity")
    )
    label = pool.index(BRAND)
    result = [pool.encode()]
    added = False
    for kind, raw in items[1:]:
        if kind in (START, END) and pool.texts[integer(raw, 20)] == "application":
            if kind == START:
                out = bytearray(raw)
                first, step, count = struct.unpack_from("<HHH", raw, 24)
                if step != ATTR.size:
                    raise ValueError("Unknown XML attribute size")
                hits = set()
                for n in range(count):
                    offset = 16 + first + n * step
                    ns, index, text, value_len, res0, dtype, value = ATTR.unpack_from(raw, offset)
                    if ns != namespace or index >= len(ids):
                        continue
                    resource = ids[index]
                    if resource == 0x01010001:
                        ATTR.pack_into(out, offset, ns, index, label, value_len, res0, VALUE_STRING, label)
                        hits.add(resource)
                    elif resource in (0x01010002, 0x0101052c):
                        if dtype != VALUE_REF or value != HOST_ICON:
                            raise ValueError("Unexpected launcher icon reference")
                        ATTR.pack_into(out, offset, ns, index, text, value_len, res0, VALUE_REF, RASTER_ICON)
                        hits.add(resource)
                if hits != {0x01010001, 0x01010002, 0x0101052c}:
                    raise ValueError("Missing expected application branding attributes")
                raw = out
            else:
                if added:
                    raise ValueError("Multiple application elements")
                result.append(add)
                added = True
        result.append(raw)
    if not added:
        raise ValueError("Application element not found")
    return struct.pack("<HHI", 3, 8, 8 + sum(map(len, result))) + b"".join(result)


def copy_entries(source, target, changes):
    names = set()
    for entry in source.infolist():
        name = entry.filename
        if name in names:
            raise ValueError(f"Duplicate APK entry: {name}")
        names.add(name)
        if re.fullmatch(r"META-INF/(?:MANIFEST\.MF|[^/]+\.(?:SF|RSA|DSA|EC))", name, re.I) or name == "stamp-cert-sha256":
            continue
        if name in changes:
            target.writestr(copy.copy(entry), changes.pop(name))
        else:
            with source.open(entry) as old, target.open(copy.copy(entry), "w") as new:
                shutil.copyfileobj(old, new, length=1024 * 1024)


def build(host, dex, icon, demo, output):
    if output.exists():
        raise ValueError("Output already exists; choose a fresh path")
    with host.open("rb") as source:
        actual = hashlib.file_digest(source, "sha256").hexdigest()
    if actual != BASE_SHA256:
        raise ValueError(f"Unexpected base APK SHA-256: {actual}")
    icon_bytes = icon.read_bytes()
    with zipfile.ZipFile(host, "r") as source:
        names = source.namelist()
        if not all(name in names for name in ICON_FILES):
            raise ValueError("Host launcher icon files missing")
        dex_indices = [int(match[1] or "1") for name in names
                       if (match := re.fullmatch(r"classes(\d*)\.dex", name))]
        if sorted(dex_indices) != list(range(1, max(dex_indices) + 1)):
            raise ValueError("Unexpected host DEX numbering")
        dex_name = f"classes{max(dex_indices) + 1}.dex"
        changes = {name: icon_bytes for name in ICON_FILES}
        changes["AndroidManifest.xml"] = patch_manifest(source.read("AndroidManifest.xml"))
        with zipfile.ZipFile(output, "x", compression=zipfile.ZIP_DEFLATED, compresslevel=1) as target:
            copy_entries(source, target, changes)
            if changes:
                raise ValueError("Some expected base entries were not replaced")
            target.write(dex, dex_name, compress_type=zipfile.ZIP_STORED)
            target.writestr("assets/akt/icon.png", icon_bytes)
            target.write(demo, "assets/akt/demo.mp4", compress_type=zipfile.ZIP_STORED)
    print(f"Host package {HOST_PACKAGE}; AKT code in {dex_name}")


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    for parameter in ("host", "dex", "icon", "demo", "output"):
        cli.add_argument(f"--{parameter}", required=True, type=Path)
    build(**vars(cli.parse_args()))

#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 TinyASR Android contributors
"""Insert classes.dex into the aapt2-linked APK without altering existing entries' compression."""
import sys, zipfile

def main():
    if len(sys.argv) != 4:
        raise SystemExit("usage: package_apk.py <in.apk> <classes.dex> <out.apk>")
    src, dex, dst = sys.argv[1:4]
    with zipfile.ZipFile(src, "r") as zin, zipfile.ZipFile(dst, "w") as zout:
        names = set()
        for item in zin.infolist():
            if item.filename == "classes.dex":
                continue
            data = zin.read(item.filename)
            zi = zipfile.ZipInfo(item.filename, date_time=item.date_time)
            zi.compress_type = item.compress_type
            zi.external_attr = item.external_attr
            zi.internal_attr = item.internal_attr
            zi.create_system = item.create_system
            zout.writestr(zi, data)
            names.add(item.filename)
        if "classes.dex" in names:
            raise SystemExit("duplicate classes.dex")
        # Deterministic entry: aapt2 uses fixed 1980-01-01 timestamps, so classes.dex must too
        # (zipfile.write would embed the current mtime of the .dex file and change every build).
        with open(dex, "rb") as df:
            dex_data = df.read()
        zi = zipfile.ZipInfo("classes.dex", date_time=(1980, 1, 1, 0, 0, 0))
        zi.compress_type = zipfile.ZIP_DEFLATED
        zi.external_attr = 0o644 << 16
        zout.writestr(zi, dex_data)
    print("packaged", dst, "entries:", len(names) + 1)

if __name__ == "__main__":
    main()

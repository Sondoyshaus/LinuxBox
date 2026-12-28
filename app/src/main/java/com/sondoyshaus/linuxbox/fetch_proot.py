#!/usr/bin/env python3
"""Downloads PRoot (aarch64) from the Termux repo into the project. Run once."""
import hashlib, io, pathlib, tarfile, urllib.request

REPO = "https://packages.termux.dev/apt/termux-main/"
main = pathlib.Path(__file__).parent / "app/src/main"
USR = "./data/data/com.termux/files/usr/"
WANT = {
    "proot": {"bin/proot": "jniLibs/arm64-v8a/libproot.so",
              "libexec/proot/loader": "jniLibs/arm64-v8a/libproot_loader.so"},
    "libtalloc": {"lib/libtalloc.so.2": "assets/libtalloc.so.2"},
    "libandroid-shmem": {"lib/libandroid-shmem.so": "assets/libandroid-shmem.so"},
}
get = lambda path: urllib.request.urlopen(REPO + path).read()
index = get("dists/stable/main/binary-aarch64/Packages").decode()
pkgs = {}
for block in index.split("\n\n"):
    f = dict(l.split(": ", 1) for l in block.splitlines() if ": " in l and l[0] != " ")
    if "Package" in f:
        pkgs[f["Package"]] = f

for name, files in WANT.items():
    deb = get(pkgs[name]["Filename"])
    assert hashlib.sha256(deb).hexdigest() == pkgs[name]["SHA256"], "bad checksum"
    pos = 8  # skip ar header
    while pos < len(deb):
        member = deb[pos:pos+16].decode().strip().rstrip("/")
        size = int(deb[pos+48:pos+58])
        if member.startswith("data.tar"):
            with tarfile.open(fileobj=io.BytesIO(deb[pos+60:pos+60+size])) as tar:
                for src, dst in files.items():
                    out = main / dst
                    out.parent.mkdir(parents=True, exist_ok=True)
                    out.write_bytes(tar.extractfile(USR + src).read())
                    print("wrote", dst)
        pos += 60 + size + size % 2

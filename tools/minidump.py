"""Nur zur Diagnose: Absturzstelle und mögliche Rücksprungadressen aus einem Minidump (x86-64)."""
import struct, sys
b = open(sys.argv[1], "rb").read()
n, at = struct.unpack_from("<II", b, 8)
streams = {}
for i in range(n):
    kind, size, rva = struct.unpack_from("<III", b, at + 12 * i); streams[kind] = (size, rva)
modules = []
rva = streams[4][1]
for i in range(struct.unpack_from("<I", b, rva)[0]):
    base, size, _, _, name = struct.unpack_from("<QIIII", b, rva + 4 + 108 * i)
    length = struct.unpack_from("<I", b, name)[0]
    modules.append((base, size, b[name + 4:name + 4 + length].decode("utf-16le").rsplit("/", 1)[-1]))
def where(a):
    for base, size, name in modules:
        if base <= a < base + size: return f"{name}+0x{a - base:x}"
rva = streams[6][1]
tid = struct.unpack_from("<I", b, rva)[0]
code, flags, _, address = struct.unpack_from("<IIQQ", b, rva + 8)
csize, crva = struct.unpack_from("<II", b, rva + 160)
rip = struct.unpack_from("<Q", b, crva + 0xF8)[0]; rsp = struct.unpack_from("<Q", b, crva + 0x98)[0]
print(f"=== Signal {code} an 0x{address:x}, Thread {tid}, RIP {where(rip) or hex(rip)}")
rva = streams[3][1]
for i in range(struct.unpack_from("<I", b, rva)[0]):
    t, _, _, _, _, start, size, srva, _, _ = struct.unpack_from("<IIIIQQIIII", b, rva + 4 + 48 * i)
    if t == tid:
        seen = [where(struct.unpack_from("<Q", b, srva + o)[0]) for o in range(max(0, rsp - start), min(size - 8, max(0, rsp - start) + 12000), 8)]
        print("\n".join([s for s in seen if s][:45]))

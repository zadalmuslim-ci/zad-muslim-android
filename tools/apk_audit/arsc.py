"""Minimal resources.arsc reader: resolve a resource id to its value/path.

Needed to know WHICH res/xml file the manifest actually references (network
security config, FileProvider paths, backup rules) instead of guessing from
root tags when several candidates exist.
"""
import struct

RES_TABLE_TYPE = 0x0002
RES_STRING_POOL_TYPE = 0x0001
RES_TABLE_PACKAGE_TYPE = 0x0200
RES_TABLE_TYPE_TYPE = 0x0201

TYPE_STRING = 0x03


def _u16(b, o):
    return struct.unpack_from("<H", b, o)[0]


def _u32(b, o):
    return struct.unpack_from("<I", b, o)[0]


class ArscError(Exception):
    pass


class Table:
    def __init__(self, data):
        self.data = data
        self.values = {}   # res_id -> (type_name, entry_name, value)
        self.strings = []
        self.ok = False
        self.error = None
        try:
            self._parse()
            self.ok = True
        except Exception as e:
            self.error = str(e)

    def _parse(self):
        d = self.data
        if _u16(d, 0) != RES_TABLE_TYPE:
            raise ArscError("not a resource table")
        hsize = _u16(d, 2)
        total = _u32(d, 4)
        if total > len(d):
            raise ArscError("table size past end")
        off = hsize
        # global string pool
        while off + 8 <= total:
            t = _u16(d, off)
            cs = _u32(d, off + 4)
            if t == RES_STRING_POOL_TYPE:
                self.strings = _read_pool(d, off)
            elif t == RES_TABLE_PACKAGE_TYPE:
                self._parse_package(off, cs)
            if cs < 8:
                break
            off += cs

    def _parse_package(self, off, size):
        d = self.data
        hsize = _u16(d, off + 2)
        pkg_id = _u32(d, off + 8)
        type_strings = _u32(d, off + 8 + 4 + 256)
        key_strings = _u32(d, off + 8 + 4 + 256 + 8)
        try:
            type_names = _read_pool(d, off + type_strings)
        except Exception:
            type_names = []
        try:
            key_names = _read_pool(d, off + key_strings)
        except Exception:
            key_names = []
        o = off + hsize
        end = off + size
        while o + 8 <= end:
            t = _u16(d, o)
            cs = _u32(d, o + 4)
            if cs < 8:
                break
            if t == RES_TABLE_TYPE_TYPE:
                self._parse_type(o, pkg_id, type_names, key_names)
            o += cs

    def _parse_type(self, off, pkg_id, type_names, key_names):
        d = self.data
        hsize = _u16(d, off + 2)
        size = _u32(d, off + 4)
        type_id = d[off + 8]
        flags = d[off + 9]
        entry_count = _u32(d, off + 12)
        entries_start = _u32(d, off + 16)
        tname = type_names[type_id - 1] if 0 < type_id <= len(type_names) else "type%d" % type_id
        base = off + hsize
        entries_base = off + entries_start
        offsets = []
        if flags & 0x01:  # sparse
            for i in range(entry_count):
                idx = _u16(d, base + 4 * i)
                o = _u16(d, base + 4 * i + 2) * 4
                offsets.append((idx, o))
        else:
            for i in range(entry_count):
                o = _u32(d, base + 4 * i)
                if o != 0xFFFFFFFF:
                    offsets.append((i, o))
        for idx, o in offsets:
            e = entries_base + o
            if e + 8 > off + size:
                continue
            esize = _u16(d, e)
            eflags = _u16(d, e + 2)
            key_i = _u32(d, e + 4)
            if eflags & 0x0001:  # complex/bag
                continue
            v = e + esize
            if v + 8 > off + size:
                continue
            dtype = d[v + 3]
            dval = _u32(d, v + 4)
            name = key_names[key_i] if key_i < len(key_names) else "?"
            rid = (pkg_id << 24) | (type_id << 16) | idx
            if dtype == TYPE_STRING and dval < len(self.strings):
                self.values[rid] = (tname, name, self.strings[dval])
            else:
                self.values[rid] = (tname, name, ("0x%08x" % dval) if dtype != TYPE_STRING else "")

    def resolve(self, value):
        """'@0x7f020001' or int res id -> string value or None."""
        rid = None
        if isinstance(value, int):
            rid = value
        elif isinstance(value, str) and value.startswith("@0x"):
            rid = int(value[3:], 16)
        if rid is None:
            return None
        v = self.values.get(rid)
        return v[2] if v else None

    def name_of(self, value):
        rid = None
        if isinstance(value, int):
            rid = value
        elif isinstance(value, str) and value.startswith("@0x"):
            rid = int(value[3:], 16)
        v = self.values.get(rid) if rid is not None else None
        return "%s/%s" % (v[0], v[1]) if v else None


def _read_pool(d, off):
    hsize = _u16(d, off + 2)
    count = _u32(d, off + 8)
    flags = _u32(d, off + 16)
    strings_start = _u32(d, off + 20)
    utf8 = bool(flags & (1 << 8))
    base = off + strings_start
    out = []
    for i in range(count):
        so = _u32(d, off + hsize + 4 * i)
        p = base + so
        if utf8:
            v = d[p]
            p += 1
            if v & 0x80:
                p += 1
            n = d[p]
            p += 1
            if n & 0x80:
                n = ((n & 0x7F) << 8) | d[p]
                p += 1
            out.append(d[p:p + n].decode("utf-8", "replace"))
        else:
            n = _u16(d, p)
            p += 2
            if n & 0x8000:
                n = ((n & 0x7FFF) << 16) | _u16(d, p)
                p += 2
            out.append(d[p:p + 2 * n].decode("utf-16-le", "replace"))
    return out

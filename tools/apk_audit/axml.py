"""Android binary XML (AXML) parser and encoder. Pure stdlib.

Used by the APK audit harness. Parser is tolerant of unknown chunks but raises
on structural corruption so a damaged manifest is reported, never silently
treated as empty.
"""
import struct

ANDROID_NS = "http://schemas.android.com/apk/res/android"

RES_STRING_POOL_TYPE = 0x0001
RES_XML_TYPE = 0x0003
RES_XML_START_NAMESPACE_TYPE = 0x0100
RES_XML_END_NAMESPACE_TYPE = 0x0101
RES_XML_START_ELEMENT_TYPE = 0x0102
RES_XML_END_ELEMENT_TYPE = 0x0103
RES_XML_CDATA_TYPE = 0x0104
RES_XML_RESOURCE_MAP_TYPE = 0x0180

TYPE_NULL = 0x00
TYPE_REFERENCE = 0x01
TYPE_ATTRIBUTE = 0x02
TYPE_STRING = 0x03
TYPE_FLOAT = 0x04
TYPE_DIMENSION = 0x05
TYPE_FRACTION = 0x06
TYPE_INT_DEC = 0x10
TYPE_INT_HEX = 0x11
TYPE_INT_BOOLEAN = 0x12
TYPE_INT_COLOR_ARGB8 = 0x1c
TYPE_INT_COLOR_RGB8 = 0x1d
TYPE_INT_COLOR_ARGB4 = 0x1e
TYPE_INT_COLOR_RGB4 = 0x1f

NO_ENTRY = 0xFFFFFFFF


class AxmlError(Exception):
    pass


def _u16(b, o):
    return struct.unpack_from("<H", b, o)[0]


def _u32(b, o):
    return struct.unpack_from("<I", b, o)[0]


class StringPool:
    def __init__(self, data, off):
        typ = _u16(data, off)
        if typ != RES_STRING_POOL_TYPE:
            raise AxmlError("expected string pool at %d, got 0x%04x" % (off, typ))
        hsize = _u16(data, off + 2)
        size = _u32(data, off + 4)
        count = _u32(data, off + 8)
        flags = _u32(data, off + 16)
        strings_start = _u32(data, off + 20)
        self.utf8 = bool(flags & (1 << 8))
        self.count = count
        self.strings = []
        if count == 0:
            return
        base = off + strings_start
        end = off + size
        if base > end or off + hsize + 4 * count > end:
            raise AxmlError("string pool offsets out of range")
        for i in range(count):
            so = _u32(data, off + hsize + 4 * i)
            p = base + so
            if p >= len(data):
                raise AxmlError("string offset past end")
            if self.utf8:
                v = data[p]
                p += 1
                if v & 0x80:
                    p += 1
                blen = data[p]
                p += 1
                if blen & 0x80:
                    blen = ((blen & 0x7F) << 8) | data[p]
                    p += 1
                self.strings.append(data[p:p + blen].decode("utf-8", "replace"))
            else:
                v = _u16(data, p)
                p += 2
                if v & 0x8000:
                    v = ((v & 0x7FFF) << 16) | _u16(data, p)
                    p += 2
                self.strings.append(data[p:p + 2 * v].decode("utf-16-le", "replace"))

    def get(self, i):
        if i == NO_ENTRY or i is None or i >= len(self.strings):
            return ""
        return self.strings[i]


class Attr:
    __slots__ = ("ns", "name", "res_id", "value", "raw", "vtype", "line")

    def __init__(self, ns, name, res_id, value, raw, vtype, line):
        self.ns = ns
        self.name = name
        self.res_id = res_id
        self.value = value
        self.raw = raw
        self.vtype = vtype
        self.line = line

    def __repr__(self):
        return "<Attr %s%s=%r (0x%08x) line %s>" % (
            self.ns, self.name, self.value, self.res_id or 0, self.line)


class El:
    def __init__(self, name, ns="", line=0):
        self.name = name
        self.ns = ns
        self.line = line
        self.attrs = []
        self.children = []
        self.parent = None

    # --- attribute helpers -------------------------------------------------
    def attr_obj(self, name, ns=ANDROID_NS):
        for a in self.attrs:
            if a.name == name and (ns is None or a.ns == ns):
                return a
        return None

    def get(self, name, default=None, ns=ANDROID_NS):
        a = self.attr_obj(name, ns)
        return default if a is None else a.value

    def get_bool(self, name, default=None, ns=ANDROID_NS):
        v = self.get(name, ns=ns)
        if v is None:
            return default
        if isinstance(v, bool):
            return v
        if isinstance(v, str):
            return v.strip().lower() in ("true", "1")
        return bool(v)

    def get_str(self, name, default=None, ns=ANDROID_NS):
        v = self.get(name, ns=ns)
        if v is None:
            return default
        return v if isinstance(v, str) else str(v)

    # --- tree helpers ------------------------------------------------------
    def iter(self):
        yield self
        for c in self.children:
            for x in c.iter():
                yield x

    def find_all(self, tag):
        return [e for e in self.iter() if e.name == tag]

    def find(self, tag):
        for e in self.iter():
            if e.name == tag:
                return e
        return None

    def pretty(self, depth=0):
        out = ["%s%s (%s)" % ("  " * depth, self.name, self.ns)]
        for a in self.attrs:
            out.append("%s  @%s%s=%r" % ("  " * depth, (a.ns.rsplit("/", 1)[-1] + ":") if a.ns else "", a.name, a.value))
        for c in self.children:
            out.append(c.pretty(depth + 1))
        return "\n".join(out)


class AxmlDoc:
    def __init__(self, root, pool, resmap, namespaces, attr_count, unresolved):
        self.root = root
        self.pool = pool
        self.resmap = resmap
        self.namespaces = namespaces
        self.attr_count = attr_count
        self.unresolved = unresolved  # list of (res_id, line)


def parse(data, attr_id_map=None):
    """Parse binary XML bytes -> AxmlDoc. Raises AxmlError on corruption."""
    if len(data) < 8:
        raise AxmlError("too short")
    typ = _u16(data, 0)
    if typ != RES_XML_TYPE:
        raise AxmlError("not binary XML (type 0x%04x)" % typ)
    hsize = _u16(data, 2)
    total = _u32(data, 4)
    if total > len(data):
        raise AxmlError("declared size %d > file %d" % (total, len(data)))
    off = hsize
    pool = None
    resmap = []
    namespaces = {}
    root = None
    stack = []
    attr_count = 0
    unresolved = []
    while off + 8 <= total:
        ctype = _u16(data, off)
        chsize = _u16(data, off + 2)
        csize = _u32(data, off + 4)
        if csize < 8 or off + csize > total:
            raise AxmlError("chunk 0x%04x at %d has bad size %d" % (ctype, off, csize))
        if ctype == RES_STRING_POOL_TYPE:
            pool = StringPool(data, off)
        elif ctype == RES_XML_RESOURCE_MAP_TYPE:
            n = (csize - chsize) // 4
            resmap = [_u32(data, off + chsize + 4 * i) for i in range(n)]
        elif ctype == RES_XML_START_NAMESPACE_TYPE:
            p = _u32(data, off + chsize)
            u = _u32(data, off + chsize + 4)
            if pool:
                namespaces[pool.get(p)] = pool.get(u)
        elif ctype == RES_XML_START_ELEMENT_TYPE:
            if pool is None:
                raise AxmlError("element before string pool")
            line = _u32(data, off + 8)
            ext = off + chsize
            ns_i = _u32(data, ext)
            name_i = _u32(data, ext + 4)
            attr_start = _u16(data, ext + 8)
            attr_size = _u16(data, ext + 10)
            attr_n = _u16(data, ext + 12)
            el = El(pool.get(name_i), pool.get(ns_i), line)
            abase = ext + attr_start
            for i in range(attr_n):
                ao = abase + i * attr_size
                if ao + 20 > off + csize:
                    raise AxmlError("attribute %d past chunk end" % i)
                a_ns = pool.get(_u32(data, ao))
                a_name_i = _u32(data, ao + 4)
                a_name = pool.get(a_name_i)
                raw = pool.get(_u32(data, ao + 8))
                vtype = data[ao + 15]
                vdata = _u32(data, ao + 16)
                rid = resmap[a_name_i] if a_name_i < len(resmap) else 0
                if not a_name and rid and attr_id_map:
                    a_name = attr_id_map.get(rid, "")
                if not a_name:
                    unresolved.append((rid, line))
                    a_name = "attr_0x%08x" % rid if rid else "attr_unknown_%d" % i
                if vtype == TYPE_STRING:
                    val = pool.get(vdata)
                elif vtype == TYPE_INT_BOOLEAN:
                    val = vdata != 0
                elif vtype in (TYPE_INT_DEC, TYPE_INT_HEX):
                    val = vdata
                elif vtype == TYPE_REFERENCE:
                    val = "@0x%08x" % vdata
                elif vtype == TYPE_FLOAT:
                    val = struct.unpack("<f", struct.pack("<I", vdata))[0]
                else:
                    val = raw if raw else vdata
                el.attrs.append(Attr(a_ns, a_name, rid, val, raw, vtype, line))
                attr_count += 1
            if stack:
                el.parent = stack[-1]
                stack[-1].children.append(el)
            elif root is None:
                root = el
            else:
                raise AxmlError("multiple root elements")
            stack.append(el)
        elif ctype == RES_XML_END_ELEMENT_TYPE:
            if not stack:
                raise AxmlError("end element without start")
            stack.pop()
        off += csize
    if root is None:
        raise AxmlError("no root element")
    if stack:
        raise AxmlError("%d unclosed element(s)" % len(stack))
    return AxmlDoc(root, pool, resmap, namespaces, attr_count, unresolved)


def learn_attr_ids(docs):
    """Build res_id -> attribute-name map from parsed docs that carry names."""
    m = {}
    for d in docs:
        for el in d.root.iter():
            for a in el.attrs:
                if a.res_id and a.name and not a.name.startswith("attr_"):
                    m[a.res_id] = a.name
    return m


# ---------------------------------------------------------------------------
# Encoder (used to build decoy APKs for harness self-test)
# ---------------------------------------------------------------------------
def _enc_len8(n):
    if n > 0x7F:
        return bytes([0x80 | (n >> 8), n & 0xFF])
    return bytes([n])


class _Pool:
    def __init__(self):
        self.items = []
        self.index = {}

    def add(self, s):
        if s is None:
            return NO_ENTRY
        if s not in self.index:
            self.index[s] = len(self.items)
            self.items.append(s)
        return self.index[s]

    def add_first(self, s):
        """Add at the front region (used for attribute names before resource map)."""
        return self.add(s)


def _pool_chunk(strings, utf8=True):
    data = bytearray()
    offsets = []
    for s in strings:
        offsets.append(len(data))
        enc = s.encode("utf-8")
        data += _enc_len8(len(s)) + _enc_len8(len(enc)) + enc + b"\x00"
    hsize = 28
    while len(data) % 4:
        data += b"\x00"
    count = len(strings)
    strings_start = hsize + 4 * count
    size = strings_start + len(data)
    out = struct.pack("<HHI", RES_STRING_POOL_TYPE, hsize, size)
    out += struct.pack("<IIIII", count, 0, (1 << 8) if utf8 else 0, strings_start, 0)
    for o in offsets:
        out += struct.pack("<I", o)
    return out + bytes(data)


def encode(spec, attr_ids=None):
    """spec: {'tag':str,'attrs':[(ns,name,type,value)],'children':[spec]}.

    ns: 'android' -> android namespace, None -> no namespace.
    type: 'str' | 'bool' | 'int' | 'ref'
    """
    attr_ids = attr_ids or {}
    # collect: android attribute names first (resource map covers pool prefix)
    attr_names = []
    others = []
    def walk(s):
        for (ns, name, _t, _v) in s.get("attrs", []):
            if ns == "android" and name not in attr_names:
                attr_names.append(name)
        others.append(s.get("tag"))
        for c in s.get("children", []):
            walk(c)
    walk(spec)
    pool = _Pool()
    for n in attr_names:
        pool.add(n)
    resmap = []
    for n in attr_names:
        rid = attr_ids.get(n, 0)
        resmap.append(rid)
    # remaining strings
    def add_all(s):
        pool.add(s.get("tag"))
        for (ns, name, t, v) in s.get("attrs", []):
            pool.add(name)
            if ns == "android":
                pool.add(ANDROID_NS)
                pool.add("android")
            if t == "str":
                pool.add(v)
        for c in s.get("children", []):
            add_all(c)
    add_all(spec)

    body = bytearray()
    # start namespace
    body += struct.pack("<HHIII", RES_XML_START_NAMESPACE_TYPE, 16, 24, 1, NO_ENTRY)
    body += struct.pack("<II", pool.add("android"), pool.add(ANDROID_NS))

    def emit(s, depth):
        a_list = s.get("attrs", [])
        ext_size = 20
        size = 16 + ext_size + 20 * len(a_list)
        body.extend(struct.pack("<HHIII", RES_XML_START_ELEMENT_TYPE, 16, size, 1 + depth, NO_ENTRY))
        body.extend(struct.pack("<IIHHHHHH", NO_ENTRY, pool.add(s.get("tag")), 20, 20, len(a_list), 0, 0, 0))
        for (ns, name, t, v) in a_list:
            ns_i = pool.add(ANDROID_NS) if ns == "android" else NO_ENTRY
            name_i = pool.add(name)
            raw = NO_ENTRY
            if t == "str":
                raw = pool.add(v)
                body.extend(struct.pack("<III", ns_i, name_i, raw))
                body.extend(struct.pack("<HBBI", 8, 0, TYPE_STRING, pool.add(v)))
            elif t == "bool":
                body.extend(struct.pack("<III", ns_i, name_i, NO_ENTRY))
                body.extend(struct.pack("<HBBI", 8, 0, TYPE_INT_BOOLEAN, 0xFFFFFFFF if v else 0))
            elif t == "int":
                body.extend(struct.pack("<III", ns_i, name_i, NO_ENTRY))
                body.extend(struct.pack("<HBBI", 8, 0, TYPE_INT_DEC, int(v)))
            elif t == "ref":
                body.extend(struct.pack("<III", ns_i, name_i, NO_ENTRY))
                body.extend(struct.pack("<HBBI", 8, 0, TYPE_REFERENCE, int(v)))
            else:
                raise ValueError("bad type %r" % t)
        for c in s.get("children", []):
            emit(c, depth + 1)
        body.extend(struct.pack("<HHIIII", RES_XML_END_ELEMENT_TYPE, 16, 24, 1 + depth, NO_ENTRY, NO_ENTRY))
        body.extend(struct.pack("<II", NO_ENTRY, pool.add(s.get("tag"))))

    emit(spec, 0)
    body += struct.pack("<HHIII", RES_XML_END_NAMESPACE_TYPE, 16, 24, 1, NO_ENTRY)
    body += struct.pack("<II", pool.add("android"), pool.add(ANDROID_NS))

    sp = _pool_chunk(pool.items)
    rm = struct.pack("<HHI", RES_XML_RESOURCE_MAP_TYPE, 8, 8 + 4 * len(resmap)) + b"".join(
        struct.pack("<I", r) for r in resmap)
    size = 8 + len(sp) + len(rm) + len(body)
    head = struct.pack("<HHI", RES_XML_TYPE, 8, size)
    return head + sp + rm + bytes(body)

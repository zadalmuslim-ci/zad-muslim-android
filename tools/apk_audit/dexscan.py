"""DEX string-table scanner. Pure stdlib.

Reads the string_ids/string_data tables (and type_ids) of every classes*.dex.
A type descriptor present in the string table means the code references that
type (dex keeps only referenced constants), which is what the audit needs for
"no Zip APIs", "no network APIs", "no WebView" style gates.
"""
import struct


class DexError(Exception):
    pass


class Dex:
    def __init__(self, name, data):
        self.name = name
        self.data = data
        self.error = None
        self.strings = []
        self.types = []
        self.class_count = 0
        self.method_count = 0
        self.parse()

    def _u32(self, o):
        return struct.unpack_from("<I", self.data, o)[0]

    def parse(self):
        d = self.data
        try:
            if len(d) < 0x70:
                raise DexError("too short")
            if d[:4] != b"dex\n":
                raise DexError("bad magic %r" % d[:8])
            self.version = d[4:8].decode("ascii", "replace").strip("\x00")
            file_size = self._u32(32)
            if file_size != len(d):
                raise DexError("header file_size %d != actual %d" % (file_size, len(d)))
            self.header_size = self._u32(36)
            s_size = self._u32(56)
            s_off = self._u32(60)
            t_size = self._u32(64)
            t_off = self._u32(68)
            c_size = self._u32(96)
            c_off = self._u32(100)
            m_size = self._u32(88)  # method_ids_size
            self.class_count = c_size
            self.method_count = m_size
            if s_off + 4 * s_size > len(d) or s_size > 5_000_000:
                raise DexError("string table out of range")
            offs = [self._u32(s_off + 4 * i) for i in range(s_size)]
            for o in offs:
                if o >= len(d):
                    raise DexError("string offset out of range")
                p = o
                # uleb128 utf16 length
                shift = 0
                while True:
                    b = d[p]
                    p += 1
                    if not (b & 0x80):
                        break
                    shift += 7
                    if shift > 35:
                        raise DexError("bad uleb128")
                end = d.find(b"\x00", p)
                if end < 0:
                    raise DexError("unterminated string")
                self.strings.append(d[p:end].decode("utf-8", "replace"))
            if t_off and t_size:
                if t_off + 4 * t_size > len(d):
                    raise DexError("type table out of range")
                for i in range(t_size):
                    si = self._u32(t_off + 4 * i)
                    self.types.append(self.strings[si] if si < len(self.strings) else "")
        except (DexError, struct.error, IndexError) as e:
            self.error = str(e)


# --- gates -----------------------------------------------------------------
ZIP_API_DESCRIPTORS = {
    "java.util.zip.ZipInputStream": "Ljava/util/zip/ZipInputStream;",
    "java.util.zip.ZipFile": "Ljava/util/zip/ZipFile;",
    "java.util.zip.ZipOutputStream": "Ljava/util/zip/ZipOutputStream;",
    "java.util.jar.JarFile": "Ljava/util/jar/JarFile;",
    "java.util.zip.ZipEntry": "Ljava/util/zip/ZipEntry;",
    "java.util.zip.ZipOutputStream.putNextEntry": "putNextEntry",
    "java.util.zip.ZipInputStream.getNextEntry": "getNextEntry",
}

NET_API_DESCRIPTORS = {
    "java.net.HttpURLConnection": "Ljava/net/HttpURLConnection;",
    "java.net.URL.openConnection": "openConnection",
    "java.net.Socket": "Ljava/net/Socket;",
    "java.net.ServerSocket": "Ljava/net/ServerSocket;",
    "java.net.DatagramSocket": "Ljava/net/DatagramSocket;",
    "okhttp3.OkHttpClient": "Lokhttp3/OkHttpClient;",
    "okhttp3.Request": "Lokhttp3/Request;",
    "retrofit2": "Lretrofit2/",
    "java.net.InetAddress": "Ljava/net/InetAddress;",
}

WEBVIEW_DESCRIPTORS = {
    "android.webkit.WebView": "Landroid/webkit/WebView;",
    "addJavascriptInterface": "addJavascriptInterface",
    "setJavaScriptEnabled": "setJavaScriptEnabled",
    "loadUrl": "loadUrl",
    "shouldInterceptRequest": "shouldInterceptRequest",
}

DYNLOAD_DESCRIPTORS = {
    "dalvik.system.DexClassLoader": "Ldalvik/system/DexClassLoader;",
    "dalvik.system.PathClassLoader": "Ldalvik/system/PathClassLoader;",
    "dalvik.system.InMemoryDexClassLoader": "Ldalvik/system/InMemoryDexClassLoader;",
    "System.load": "Ljava/lang/System;->load",
    "System.loadLibrary": "loadLibrary",
    "Runtime.exec": "Ljava/lang/Runtime;->exec",
    "ProcessBuilder": "Ljava/lang/ProcessBuilder;",
    "Class.forName": "Ljava/lang/Class;->forName",
}

CRYPTO_DESCRIPTORS = {
    "javax.crypto.Cipher": "Ljavax/crypto/Cipher;",
    "javax.crypto.Mac": "Ljavax/crypto/Mac;",
    "java.security.MessageDigest": "Ljava/security/MessageDigest;",
    "android.security.keystore.KeyGenParameterSpec": "Landroid/security/keystore/KeyGenParameterSpec;",
    "KeyStore": "Ljava/security/KeyStore;",
    "AES/GCM/NoPadding": "AES/GCM/NoPadding",
    "HmacSHA256": "HmacSHA256",
    "SHA-256": "SHA-256",
}

SENSITIVE_API = {
    "getExternalFilesDir": "getExternalFilesDir",
    "getExternalStorageDirectory": "getExternalStorageDirectory",
    "MediaStore": "Landroid/provider/MediaStore",
    "ClipboardManager": "Landroid/content/ClipboardManager;",
    "TelephonyManager": "Landroid/telephony/TelephonyManager;",
    "LocationManager": "Landroid/location/LocationManager;",
    "AccountManager": "Landroid/accounts/AccountManager;",
    "Settings.Secure": "Landroid/provider/Settings$Secure;",
    "getDeviceId": "getDeviceId",
    "getImei": "getImei",
}


def scan_dexes(dexes):
    """dexes: list[Dex]. Returns dict of gate -> {label: [dex names]}."""
    all_strings = {}
    for d in dexes:
        for s in d.strings:
            all_strings.setdefault(s, []).append(d.name)
    result = {"all_strings": all_strings, "dex_errors": []}
    for d in dexes:
        if d.error:
            result["dex_errors"].append((d.name, d.error))
    for gate, table in (
        ("zip_apis", ZIP_API_DESCRIPTORS),
        ("net_apis", NET_API_DESCRIPTORS),
        ("webview", WEBVIEW_DESCRIPTORS),
        ("dynload", DYNLOAD_DESCRIPTORS),
        ("crypto", CRYPTO_DESCRIPTORS),
        ("sensitive_api", SENSITIVE_API),
    ):
        hits = {}
        for label, needle in table.items():
            if needle in all_strings:
                hits[label] = sorted(set(all_strings[needle]))
        result[gate] = hits
    return result

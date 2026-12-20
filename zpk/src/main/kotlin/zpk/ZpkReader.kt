/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zpk

import org.tukaani.xz.LZMA2InputStream
import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.security.MessageDigest
import java.util.zip.CRC32

open class ZpkCorruptException(m: String) : IOException(m)

/** المفتاح مش موجود: الحزمة مش تالفة، المفاتيح هى اللى مش محمّلة. الرسالة للمستخدم لازم تفرّق. */
class ZpkNoKeyException(m: String) : ZpkCorruptException(m)

/** الختم مش بيتفتح: مفتاح غلط أو شريحة مضروبة — AES-GCM مش بيفرّق بينهم، فالتسمية لازم تشيل الحالتين. */
class ZpkSealException(m: String) : ZpkCorruptException(m)

/** المانيفست مش مطابق أو مش مقروء: الحزمة ممكن تكون سليمة، واللى ناقص هو المرجع اللى بتتأكد منه. */
class ZpkManifestException(m: String) : ZpkCorruptException(m)

/** مدى مش موجود في الحزمة (طلب بره الحد) — مش تلف. */
class ZpkRangeException(m: String) : ZpkCorruptException(m)

/** 2026-12-11 (V5): ملف واحد أكبر من اللى ذاكرة الجهاز تحجزه مرة واحدة. الحزمة سليمة، والقراءة هى المرفوضة،
 *  و`PackFault` بيحوّلها لسطر عربى. قبل كده كانت `ByteArray(f.len)` بتضرب `OutOfMemoryError` وتسقّط العملية. */
class ZpkTooLargeException(m: String) : ZpkCorruptException(m)

/** Kotlin reader for ZPK1 v2 — the only ZPK reader in this tree. Never extracts to disk.
 *  crc32 catches accidents only; the sha256 manifest check (setManifest) is what ties each file to the build. */
class ZpkReader(private val ch: FileChannel, private val length: Long, cacheBudget: Long = 8L shl 20,
                private val baseOffset: Long = 0L) : Closeable {
    /** v3: every chunk is AES-256-GCM sealed with this pack's DEK; null until setKey (v2 packs never need it). */
    private var dek: ByteArray? = null
    private var packId = ""
    private val version: Int
    private class F(val start: Long, val len: Long, val crc: Int)


    private val chunkSize: Int
    private val total: Long
    private val cOff: LongArray
    private val cLen: IntArray
    private val cCrc: IntArray
    private val files = HashMap<String, F>()
    /** 2026-12-11 (V5): أطول مدخل فى الفهرس، معروف من الفهرس وقت الفتح قبل أى حجز. */
    private var largest = 0L
    /** سقف الحجز الواحد على ذاكرة العملية دى. */
    private val entryLimit = EntryCap.limitFor(Runtime.getRuntime().maxMemory())
    private val verified = HashSet<String>()
    private val budget = maxOf(1L, cacheBudget)
    private val lru = object : LinkedHashMap<Int, ByteArray>(16, 0.75f, true) {}
    private var cacheBytes = 0L
    private val digest = HashMap<Int, ByteArray>()
    @Volatile private var expect: Map<String, String>? = null
    var decodedChunks = 0L; private set

    private fun bad(m: String) = ZpkCorruptException(m)
    private fun man(m: String) = ZpkManifestException(m)
    private fun rng(m: String) = ZpkRangeException(m)
    private fun crc(a: ByteArray, o: Int, n: Int): Int { val c = CRC32(); c.update(a, o, n); return c.value.toInt() }
    /** 8 lowercase hex digits of an Int, without String.format: the AAD of every sealed chunk builds one of these,
     *  and "%08x".format was measured at 70 us against 1.7 us for this loop (it parses the pattern every call). */
    private fun hex8(v: Int): String {
        val h = "0123456789abcdef"
        val c = CharArray(8)
        var x = v
        for (i in 7 downTo 0) { c[i] = h[x and 0xf]; x = x ushr 4 }
        return String(c)
    }

    private fun rd(pos: Long, n: Int): ByteArray {
        if (pos < 0 || n < 0 || pos + n > length) throw bad("read out of range")
        val bb = ByteBuffer.allocate(n)
        while (bb.hasRemaining()) { val r = ch.read(bb, baseOffset + pos + bb.position()); if (r < 0) throw bad("truncated") }
        return bb.array()
    }

    init {
        try {
            if (baseOffset < 0 || length < 0 || baseOffset > ch.size() || length > ch.size() - baseOffset) throw bad("container range")
            if (length < HEADER + 4) throw bad("too short")
            val hb = rd(0, HEADER); val h = ByteBuffer.wrap(hb).order(ByteOrder.LITTLE_ENDIAN)
            if (h.getInt(0) != 0x314B505A) throw bad("bad magic")
            if (crc(hb, 0, HEADER - 4) != h.getInt(HEADER - 4)) throw bad("header crc")
            val v = h.getInt(4)
            if (v != 2 && v != 3) throw bad("bad version")
            version = v
            val cs = h.getInt(8).toLong() and 0xffffffffL
            val cc = h.getInt(12).toLong() and 0xffffffffL
            val fc = h.getInt(16).toLong() and 0xffffffffL
            val io = h.getLong(20); total = h.getLong(28)
            if (cs < 4096 || cs > (16 shl 20)) throw bad("chunkSize")
            // A pack is addressed by Int chunk offsets and its last chunk length is computed in Int, so above
            // Int.MAX_VALUE that computation overflows and a read crashes instead of failing closed. Refuse it here,
            // at the header, before any arithmetic. (The shipped corpus is ~450 MB; this is a limit, not a size.)
            if (total < 0 || total > Int.MAX_VALUE.toLong()) throw bad("total " + total + " bytes: this reader refuses a pack above " + Int.MAX_VALUE + " bytes (2 GiB)")
            if (cc != (total + cs - 1) / cs) throw bad("chunkCount does not match total/chunkSize")
            if (io < HEADER || io >= length) throw bad("indexOffset")
            val ilen = length - io
            if (ilen < 4 || ilen > (64L shl 20)) throw bad("index length")
            if (cc * 16 + fc * 32 + 4 > ilen) throw bad("index too short for its counts")
            chunkSize = cs.toInt(); val chunkCount = cc.toInt(); val fcI = fc.toInt()
            val ia = rd(io, ilen.toInt()); val b = ByteBuffer.wrap(ia).order(ByteOrder.LITTLE_ENDIAN)
            if (crc(ia, 0, ia.size - 4) != b.getInt(ia.size - 4)) throw bad("index crc")
            cOff = LongArray(chunkCount); cLen = IntArray(chunkCount); cCrc = IntArray(chunkCount)
            var expectOff = HEADER.toLong()
            for (i in 0 until chunkCount) {
                val o = b.getLong(); val l = b.getInt().toLong() and 0xffffffffL; cCrc[i] = b.getInt()
                if (o != expectOff) throw bad("chunk $i not contiguous")
                if (l < 1 || l > 2L * cs + 1024) throw bad("chunk $i length")
                cOff[i] = o; cLen[i] = l.toInt(); expectOff = o + l
            }
            if (expectOff != io) throw bad("chunks do not end at the index")
            val poolLen = ia.size - 4L - cc * 16 - fc * 32
            val poolStart = chunkCount * 16 + fcI * 32
            var ppos = 0L
            /* 2026-12-11: files are NOT stored in table order and the data stream carries small alignment gaps.
               Measured on the shipped corpus: 13 entries out of order, 14 gaps of 168-336 bytes summing 2551,
               stream ending exactly at total. The old check demanded st == running sum, so a pack whose header
               crc, index crc and all 239 chunk crcs are valid was rejected as corrupt. Validate coverage
               order-independently: in bounds, no overlaps, bounded padding gaps, exact end. */
            val starts = LongArray(fcI); val lens = LongArray(fcI)
            for (i in 0 until fcI) {
                val po = b.getInt().toLong() and 0xffffffffL; val pl = b.getInt().toLong() and 0xffffffffL
                val st = b.getLong(); val ln = b.getLong(); val fcrc = b.getInt(); b.getInt()
                if (po != ppos || pl < 1 || pl > 1024 || po + pl > poolLen) throw bad("path table")
                ppos += pl
                if (st < 0 || ln < 0 || st + ln > total) throw bad("file $i range")
                if (ln > largest) largest = ln
                starts[i] = st; lens[i] = ln
                val name = String(ia, poolStart + po.toInt(), pl.toInt(), Charsets.UTF_8)
                if (!okPath(name)) throw bad("illegal path")
                if (files.put(name, F(st, ln, fcrc)) != null) throw bad("duplicate path")
            }
            if (ppos != poolLen) throw bad("pool length")
            val order = Array(fcI) { it }
            java.util.Arrays.sort(order, Comparator { x, y -> java.lang.Long.compare(starts[x], starts[y]) })
            var prev = 0L
            for (oi in order) {
                val st = starts[oi]
                if (st < prev) throw bad("file $oi overlaps the previous file")
                if (st - prev > MAX_PAD_GAP) throw bad("file $oi leaves a " + (st - prev) + " byte hole")
                prev = st + lens[oi]
            }
            if (prev != total) throw bad("files do not cover the data")
            /* 2026-12-11: the open used to decode the first and the last chunk here (and again in setKey for v3).
               That is up to 2 x chunkSize of LZMA2 work - measured 15.4 MB/s at an 8 MB dictionary, so 65-70 ms
               for each 1 MB chunk - plus two decoded chunks held in the cache, for a check nothing needs: the
               header crc, the index crc, the chunk contiguity and every chunk's own crc on decode already fail
               closed, and a corrupted chunk is caught the first time it is read, not at open. */
        } catch (e: ZpkCorruptException) { throw e } catch (e: RuntimeException) { throw bad("malformed: " + e.javaClass.simpleName) }
    }

    val paths: Set<String> get() = files.keys
    fun length(path: String): Long = (files[path] ?: throw java.io.FileNotFoundException(path)).len

    /** أطول مدخل معلن فى الفهرس. معروف من الفتح، فالسقف بيتطبّق قبل أى `ByteArray`. */
    val largestEntry: Long get() = largest
    /** سقف الحجز الواحد على الجهاز ده (ربع ذاكرة العملية، بأرضية ١٦ ميجا). */
    fun entryLimitBytes(): Long = entryLimit

    /** بيرمي `ZpkTooLargeException` قبل الحجز لو المدخل فوق سقف الجهاز. */
    private fun cap(path: String, f: F) {
        EntryCap.refusal(f.len, entryLimit)?.let { throw ZpkTooLargeException(path + ": " + it) }
    }

    /** True when this pack carries the entry (no decompression). */
    fun has(path: String): Boolean = files.containsKey(path)

    /** Every file read afterwards must match its sha256 from the build manifest; names not in it are refused. */
    fun setManifest(m: Map<String, String>) { expect = HashMap(m) }

    @Synchronized private fun chunk(n: Int): ByteArray {
        if (n < 0 || n >= cOff.size) throw bad("chunk range")
        lru[n]?.let { return it }
        val wantL = if (n == cOff.size - 1) total - n.toLong() * chunkSize else chunkSize.toLong()
        if (wantL < 1 || wantL > chunkSize.toLong()) throw bad("chunk " + n + " length " + wantL + " outside 1.." + chunkSize)
        val want = wantL.toInt()
        val comp = rd(cOff[n], cLen[n]).let { if (version == 3) unseal(n, it) else it }
        val out = ByteArray(want); var got = 0
        try {
            LZMA2InputStream(ByteArrayInputStream(comp), chunkSize).use { ins ->
                while (got < want) { val r = ins.read(out, got, want - got); if (r < 0) break; got += r }
                if (got != want) throw bad("chunk $n short")
                if (ins.read() != -1) throw bad("chunk $n longer than the index says")
            }
        } catch (e: ZpkCorruptException) { throw e } catch (e: Exception) { throw bad("chunk $n decode: " + e.javaClass.simpleName) }
        if (crc(out, 0, want) != cCrc[n]) throw bad("chunk $n crc mismatch")
        val dg = MessageDigest.getInstance("SHA-256").digest(out)
        val first = digest[n]
        if (first == null) digest[n] = dg else if (!MessageDigest.isEqual(first, dg)) throw bad("chunk $n differs from its first decode")
        lru[n] = out; cacheBytes += out.size; decodedChunks++
        val it = lru.entries.iterator()
        while (cacheBytes > budget && lru.size > 1 && it.hasNext()) { val e = it.next(); if (e.key == n) continue; cacheBytes -= e.value.size; it.remove() }
        return out
    }

    /** v3 chunk = nonce(12) || AES-256-GCM(compressed chunk). AAD ties the blob to this pack, this chunk index and this
     *  chunk's crc, so a chunk moved from another pack, or from another position, will not open. */
    private fun unseal(n: Int, blob: ByteArray): ByteArray {
        val k = dek ?: throw ZpkNoKeyException("no key for pack " + packId)
        if (blob.size < 29) throw bad("chunk " + n + " too short to be sealed")
        val aad = ("v3|" + packId + "|" + n + "|" + hex8(cCrc[n])).toByteArray(Charsets.US_ASCII)
        try {
            val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            c.init(javax.crypto.Cipher.DECRYPT_MODE, javax.crypto.spec.SecretKeySpec(k, "AES"),
                   javax.crypto.spec.GCMParameterSpec(128, blob.copyOf(12)))
            c.updateAAD(aad)
            return c.doFinal(blob, 12, blob.size - 12)
        } catch (e: Throwable) { throw ZpkSealException("chunk " + n + " will not open: " + e.javaClass.simpleName) }
    }

    /** Gives the reader the pack's DEK (v3 packs only). A wrong key still fails here and loudly: the first chunk is
     *  unsealed (AES-256-GCM over one chunk, measured at gigabyte-per-second rates) and its AAD - pack id, chunk index
     *  and chunk crc - must match. What no longer happens here is the LZMA2 decode of that chunk: it proved nothing
     *  about the key that the unseal did not already prove, and cost 65-70 ms at an 8 MB dictionary. */
    fun setKey(id: String, key: ByteArray) {
        // 2026-12-11 (F1): مفتاح تانى على قارئ مفتوح = استبدال بعد التحقق. بيترفض بدل ما يتبدّل بصمت.
        val cur = dek
        if (cur != null && !java.security.MessageDigest.isEqual(cur, key)) throw ZpkSealException("pack " + packId + " was already opened with another key")
        packId = id; dek = key.copyOf()
        if (version == 3 && cOff.isNotEmpty()) unseal(0, rd(cOff[0], cLen[0]))
    }

    val encrypted: Boolean get() = version == 3

    private fun readRaw(f: F, off: Long, n: Int): ByteArray {
        val r = ByteArray(n); var w = 0; var pos = f.start + off
        while (w < n) {
            val c = chunk((pos / chunkSize).toInt()); val co = (pos % chunkSize).toInt()
            val k = minOf(n - w, c.size - co); if (k <= 0) throw bad("chunk shorter than index")
            System.arraycopy(c, co, r, w, k); w += k; pos += k
        }
        return r
    }

    private fun verify(path: String, f: F) {
        synchronized(verified) { if (path in verified) return }
        val c = CRC32(); val md = MessageDigest.getInstance("SHA-256")
        var done = 0L
        while (done < f.len) { val k = minOf(1L shl 20, f.len - done).toInt(); val b = readRaw(f, done, k); c.update(b); md.update(b); done += k }
        if (c.value.toInt() != f.crc) throw bad("file crc $path")
        expect?.let { m ->
            val want = m[path] ?: throw man("entry not in manifest: $path")
            val got = md.digest().joinToString("") { "%02x".format(it) }
            if (got != want) throw man("sha256 mismatch against manifest: $path")
        }
        synchronized(verified) { verified.add(path) }
    }

    /** Reads an entry without the whole-file crc/sha256 pass. Chunk crcs still apply, so corruption is still
     *  caught; use this when the caller hashes the content itself or does not need the manifest check. */
    fun readUnverified(path: String): ByteArray {
        val f = files[path] ?: throw java.io.FileNotFoundException(path)
        if (f.len > Int.MAX_VALUE) throw rng("file too large")
        cap(path, f)
        return readRaw(f, 0, f.len.toInt())
    }

    fun readAll(path: String): ByteArray {
        val f = files[path] ?: throw java.io.FileNotFoundException(path)
        if (f.len > Int.MAX_VALUE) throw rng("file too large")
        cap(path, f)
        verify(path, f); return readRaw(f, 0, f.len.toInt())
    }

    override fun close() = ch.close()

    companion object {
        const val HEADER = 40

        /** Largest tolerated alignment hole between two files in the data stream (measured gaps: 168-336 bytes). */
        const val MAX_PAD_GAP = 1L shl 20
        fun okPath(p: String): Boolean {
            if (p.isEmpty() || p.length > 512) return false
            for (s in p.split("/")) {
                if (s.isEmpty() || s == "." || s == ".." || s.endsWith(".")) return false
                for (c in s) if (!((c in 'a'..'z') || (c in 'A'..'Z') || (c in '0'..'9') || c == '.' || c == '_' || c == '-')) return false
            }
            return true
        }
        fun open(f: java.io.File, cacheBudget: Long = 8L shl 20): ZpkReader {
            val r = java.io.RandomAccessFile(f, "r")
            try { return ZpkReader(r.channel, f.length(), cacheBudget) } catch (e: Throwable) { r.close(); throw e }
        }
        /** Opens a pack and, when it is a v3 pack, hands it its DEK. A null key leaves a v3 pack shut: every entry read
         *  fails and the caller hides that entry, while the rest of the app keeps working. */
        fun open(f: java.io.File, cacheBudget: Long, id: String, key: ByteArray?): ZpkReader {
            val r = open(f, cacheBudget)
            try {
                if (r.encrypted && key == null) throw ZpkNoKeyException("no key for pack " + id)
                if (key != null) r.setKey(id, key)
                return r
            } catch (e: Throwable) { r.close(); throw e }
        }
        fun parseManifest(text: String): Map<String, String> {
            val lines = text.split("\n").filter { it.isNotEmpty() }
            if (lines.isEmpty()) throw ZpkManifestException("manifest empty")
            if (!lines[0].startsWith("ZPKMANIFEST2 ")) throw ZpkManifestException("manifest header")
            val end = lines.last(); if (!end.startsWith("ZPKMANIFEST2-END ")) throw ZpkManifestException("manifest end")
            val body = lines.dropLast(1).joinToString("\n") + "\n"
            val fp = MessageDigest.getInstance("SHA-256").digest(body.toByteArray(Charsets.US_ASCII)).joinToString("") { "%02x".format(it) }
            if (end.removePrefix("ZPKMANIFEST2-END ") != fp) throw ZpkManifestException("manifest fingerprint")
            val n = lines[0].removePrefix("ZPKMANIFEST2 ").toInt()
            val m = HashMap<String, String>()
            for (l in lines.subList(1, lines.size - 1)) {
                // A line with no separator reached substring(0, -1) and threw an unchecked exception
                // instead of the typed corrupt-file exception the caller catches (V75).
                val i = l.indexOf(' ')
                if (i <= 0 || i == l.length - 1) throw ZpkManifestException("manifest line without name or hash")
                val name = l.substring(i + 1)
                val hash = l.substring(0, i)
                // A name has to be the same plain relative path the in-pack index accepts (okPath at the index
                // read): `../x` walks out of the pack, a NUL byte ends the string at the filesystem layer, a
                // trailing dot or a doubled slash names a different file than it prints. The manifest used to skip
                // that check, so a pack could claim a name its own index would have refused.
                if (!okPath(name)) throw ZpkManifestException("manifest name is not a safe path")
                // A repeated name overwrote the earlier hash in silence, and the count check then passed against
                // the smaller map: two different files claimed one name with nothing in the pack showing it.
                if (m.put(name, hash) != null) throw ZpkManifestException("manifest duplicate name")
            }
            if (m.size != n) throw ZpkManifestException("manifest count")
            return m
        }
    }
}
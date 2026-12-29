package com.example.domain

import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

object GitBlobHasher {

    private const val BUFFER_SIZE = 64 * 1024
    private val HEX_CHARS = "0123456789abcdef".toCharArray()

    /**
     * Computes exact Git blob SHA-1 for an in-memory byte array:
     * SHA-1("blob <byteLength>\0<bytes>")
     */
    fun hashBytes(bytes: ByteArray): String {
        return hashStream(ByteArrayInputStream(bytes), bytes.size.toLong())
    }

    /**
     * Computes exact Git blob SHA-1 for a UTF-8 string.
     */
    fun hashUtf8(text: String): String {
        return hashBytes(text.toByteArray(Charsets.UTF_8))
    }

    /**
     * Computes exact Git blob SHA-1 from a file without loading the entire file into memory.
     */
    fun hashFile(file: File): String {
        FileInputStream(file).use { input ->
            return hashStream(input, file.length())
        }
    }

    /**
     * Streams bytes from [input] using a fixed 64KB buffer and computes Git blob SHA-1.
     */
    fun hashStream(input: InputStream, expectedLength: Long, bufferSize: Int = BUFFER_SIZE): String {
        require(expectedLength >= 0L) { "Expected byte length must be non-negative" }
        val digest = MessageDigest.getInstance("SHA-1")
        val header = "blob $expectedLength\u0000".toByteArray(Charsets.US_ASCII)
        digest.update(header)

        val buffer = ByteArray(bufferSize)
        var totalRead = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
            totalRead += read
        }
        check(totalRead == expectedLength) {
            "Byte length mismatch while hashing Git blob: expected $expectedLength, read $totalRead"
        }
        return toHex(digest.digest())
    }

    /**
     * Copies [input] to [output] in chunks while calculating both total byte count
     * and the file content — callers can then hash with [hashFile] on the staged file
     * since Git blob SHA-1 requires `<byteLength>` in the header before the content.
     */
    fun copyWithLimit(
        input: InputStream,
        output: OutputStream,
        maxFileBytes: Long,
        onBytesWritten: (Long) -> Unit = {},
    ): Long {
        val buffer = ByteArray(BUFFER_SIZE)
        var written = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            written += read
            if (written > maxFileBytes) {
                throw FileTooLargeException(written, maxFileBytes)
            }
            output.write(buffer, 0, read)
            onBytesWritten(read.toLong())
        }
        return written
    }

    internal fun toHex(bytes: ByteArray): String {
        val chars = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            chars[i * 2] = HEX_CHARS[v ushr 4]
            chars[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(chars)
    }

    class FileTooLargeException(val actualBytes: Long, val maxBytes: Long) :
        Exception("File exceeds maximum allowed size (${PathUtils.formatBytes(maxBytes)})")
}

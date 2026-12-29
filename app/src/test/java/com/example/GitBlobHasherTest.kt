package com.example

import com.example.domain.GitBlobHasher
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File

class GitBlobHasherTest {

    @Test
    fun hashEmptyBytes_matchesKnownGitEmptyBlobSha() {
        // git hash-object -t blob /dev/null
        assertEquals(
            "e69de29bb2d1d6434b8b29ae775ad8c2e48c5391",
            GitBlobHasher.hashBytes(ByteArray(0)),
        )
    }

    @Test
    fun hashUtf8_matchesKnownGitHashObjectVectors() {
        // printf 'what is up, doc?' | git hash-object --stdin
        assertEquals(
            "bd9dbf5aae1a3862dd1526723246b20206e5fc37",
            GitBlobHasher.hashUtf8("what is up, doc?"),
        )
        // printf 'hello\n' | git hash-object --stdin
        assertEquals(
            "ce013625030ba8dba906f756967f9e9ca394464a",
            GitBlobHasher.hashUtf8("hello\n"),
        )
    }

    @Test
    fun hashStream_matchesAcrossTinyBufferBoundariesAndBinaryBytes() {
        val binary = ByteArray(1024) { index -> ((index * 37) and 0xFF).toByte() }
        val expected = GitBlobHasher.hashBytes(binary)
        val actualSmallBuf = GitBlobHasher.hashStream(
            input = ByteArrayInputStream(binary),
            expectedLength = binary.size.toLong(),
            bufferSize = 17,
        )
        assertEquals(expected, actualSmallBuf)
    }

    @Test
    fun hashFile_matchesInMemoryHash() {
        val temp = File.createTempFile("gitblob_test", ".bin")
        try {
            val content = byteArrayOf(0x00, 0x01, 0x7F, 0x80.toByte(), 0xFF.toByte(), 0x0A)
            temp.writeBytes(content)
            assertEquals(GitBlobHasher.hashBytes(content), GitBlobHasher.hashFile(temp))
        } finally {
            temp.delete()
        }
    }
}

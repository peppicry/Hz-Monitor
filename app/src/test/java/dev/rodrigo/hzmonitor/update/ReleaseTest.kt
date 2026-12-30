package dev.rodrigo.hzmonitor.update

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class ReleaseTest {
    private val hash = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    private val release = Release("1.10.0", 3, hash)

    @Test fun comparesNumericComponents() {
        assertTrue(isNewer("1.10.0", "1.9.9"))
        assertTrue(isNewer("2.0.0", "1.10.0"))
        assertTrue(isNewer("1.7.1", "1.7.0"))
        assertFalse(isNewer("1.7.0", "1.7.0"))
        assertFalse(isNewer("1.6.0", "1.7.0"))
    }

    @Test fun ignoresNonStableOrMalformedTags() {
        listOf("1.8.0-rc1", "1.7", "01.09.99", "2.0.0/extra", "99999999999.0.0", " 3.0.0").forEach {
            assertFalse(isNewer(it, "1.7.0"))
        }
    }

    @Test fun onlyAcceptsBoundedReleaseMetadata() {
        assertEquals(release, release.validate("1.7.0"))
        assertEquals("https://github.com/peppicry/Hz-Monitor/releases/download/v1.10.0/Hz-Monitor-1.10.0.apk", release.url)
        listOf(release.copy(size = 0), release.copy(size = MAX_APK + 1), release.copy(sha = "bad"),
            release.copy(version = "1.7.0")).forEach {
            assertThrows(InvalidRelease::class.java) { it.validate("1.7.0") }
        }
    }

    @Test fun verifiesCompleteDownload() {
        val output = ByteArrayOutputStream()
        var percent = 0
        release.copyVerified("abc".byteInputStream(), output) { percent = it }
        assertEquals("abc", output.toString())
        assertEquals(100, percent)
    }

    @Test fun rejectsIncompleteOversizedAndAlteredFiles() {
        for (content in listOf("", "ab", "abcd", "xyz")) {
            assertThrows(IntegrityFailure::class.java) {
                release.copyVerified(content.byteInputStream(), ByteArrayOutputStream()) {}
            }
        }
    }

    @Test fun checksIdentityAndVersionOfInstalledApp() {
        fun verify(pkg: String = "test.app", code: Long = 26, signers: Set<String> = setOf("cert"),
                   name: String = "1.8.0") =
            checkPackage("test.app", 25, setOf("cert"), "1.8.0", pkg, code, signers, name)
        verify()
        assertThrows(IncompatiblePackage::class.java) { verify(pkg = "other.app") }
        assertThrows(IncompatiblePackage::class.java) { verify(code = 25) }
        assertThrows(IncompatiblePackage::class.java) { verify(code = 24) }
        assertThrows(IncompatiblePackage::class.java) { verify(name = "1.7.1") }
        assertThrows(IncompatiblePackage::class.java) { verify(signers = emptySet()) }
        assertThrows(IncompatiblePackage::class.java) { verify(signers = setOf("wrong")) }
        assertThrows(IncompatiblePackage::class.java) { verify(signers = setOf("cert","extra")) }
    }
}

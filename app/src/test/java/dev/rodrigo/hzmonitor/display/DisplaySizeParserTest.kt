package dev.rodrigo.hzmonitor.display

import org.junit.Assert.*
import org.junit.Test
import dev.rodrigo.hzmonitor.R

class DisplaySizeParserTest {
    @Test fun usesTheOverrideInsteadOfTheVideoMode() {
        val result = DisplaySizeParser.parse("Physical size: 1080x2340\nOverride size: 1096x2374")!!
        assertEquals("1096 × 2374", result.dimensions.label)
        assertTrue(result.forced)
    }

    @Test fun successfulPhysicalOnlyResponseIsNotCalledForced() {
        val result = DisplaySizeParser.parse("Physical size: 1440x3120")!!
        assertEquals("1440 × 3120", result.dimensions.label)
        assertFalse(result.forced)
    }

    @Test fun equalSizesDoNotClaimAChangedResolution() {
        assertFalse(DisplaySizeParser.parse("Physical size: 1080x2340\nOverride size: 1080x2340")!!.forced)
    }

    @Test fun acceptsWhitespaceWithoutReorderingTheDimensions() {
        val result = DisplaySizeParser.parse("\r\n Physical size: 2340x1080 \r\n Override size: 2374x1096\r\n")!!
        assertEquals("2374 × 1096", result.dimensions.label)
    }

    @Test fun rejectsErrorsIncompleteResponsesAndInvalidDimensions() {
        listOf(null, "", "Permission denied", "Override size: 1096x2374",
            "Physical size: 1080x2340\nOverride size: invalid",
            "Physical size: 1080x2340\nRemote exception: denied",
            "Physical size: 0x2340", "Physical size: -1x2340",
            "Physical size: 999999999999x2340",
            "Physical size: 1080x2340\nOverride size: 1096x2374\nError: denied"
        ).forEach { assertNull("Must not invent a resolution for: $it", DisplaySizeParser.parse(it)) }
    }

    @Test fun unknownHdrIsDifferentFromConfirmedLackOfSupport() {
        assertEquals(R.string.not_reported.toString(), DisplayDetails().hdrLabel { it.toString() })
        assertEquals(R.string.unsupported.toString(), DisplayDetails(hdrFormats = emptyList()).hdrLabel { it.toString() })
        assertEquals("HDR10 · HLG", DisplayDetails(hdrFormats = listOf("HDR10", "HLG", "HDR10")).hdrLabel { it.toString() })
    }
}

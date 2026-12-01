package com.mobin.filemanager

import org.junit.Assert.assertEquals
import org.junit.Test

class FileManagerModelsTest {
    @Test
    fun storageFractionUsesTheAvailableRange() {
        assertEquals(0.5f, StorageInfo(total = 100L, free = 50L).fraction, 0.0001f)
        assertEquals(0f, StorageInfo(total = 100L, free = 200L).fraction, 0.0001f)
        assertEquals(0f, StorageInfo(total = 0L, free = 0L).fraction, 0.0001f)
        assertEquals(1f, StorageInfo(total = 100L, free = -10L).fraction, 0.0001f)
    }
    @Test
    fun storageUsageClampsToValidRange() {
        assertEquals(75L, StorageInfo(total = 100L, free = 25L).used)
        assertEquals(0L, StorageInfo(total = 100L, free = 150L).used)
        assertEquals(100L, StorageInfo(total = 100L, free = -10L).used)
        assertEquals(0L, StorageInfo(total = -100L, free = 10L).used)
    }

    @Test
    fun fileMimeTypesAreResolvedCaseInsensitively() {
        assertEquals("text/html", mimeFromName("index.HTML"))
        assertEquals("application/json", mimeFromName("data.Json"))
        assertEquals("application/zip", mimeFromName("backup.ZIP"))
        assertEquals("*/*", mimeFromName("unknown.bin"))
        assertEquals("*/*", mimeFromName(null))
    }

    @Test
    fun archivePathSegmentsCannotContainTraversalOrSeparators() {
        assertEquals("report.pdf", safeArchiveSegment("report.pdf"))
        assertEquals("sub folder", safeArchiveSegment("sub folder"))
        assertEquals("secret.txt", safeArchiveSegment("../secret.txt"))
        assertEquals("secret.txt", safeArchiveSegment("..\\\\secret.txt"))
        assertEquals("folderfile.html", safeArchiveSegment("folder/file.html"))
        assertEquals("folderfile.html", safeArchiveSegment("folder\\\\file.html"))
        assertEquals("item", safeArchiveSegment(".."))
        assertEquals("item", safeArchiveSegment("   "))
    }

    @Test
    fun byteFormattingAndPersianDigitConversionAreStable() {
        assertEquals("۱۲۳", toPersianDigits("123"))
        assertEquals("۱ کیلوبایت", formatBytes(1024L))
        assertEquals("۰ بایت", formatBytes(0L))
    }

}

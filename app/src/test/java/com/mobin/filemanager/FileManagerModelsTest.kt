package com.mobin.filemanager

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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


    @Test
    fun versionComparisonHandlesDifferentComponentLengths() {
        assertTrue(compareVersionNames("1.0.2", "1.0.1") > 0)
        assertTrue(compareVersionNames("2.0.0", "1.99.99") > 0)
        assertEquals(0, compareVersionNames("1.2", "1.2.0"))
        assertTrue(compareVersionNames("1.1.9", "1.2.0") < 0)
    }

    @Test
    fun copyPreflightRejectsUnboundedOrInsufficientOperations() {
        assertTrue(isCopyPlanAllowed(CopyPlan(10L, 2), 100L * 1024L * 1024L))
        assertFalse(isCopyPlanAllowed(CopyPlan(MAX_COPY_BYTES + 1L, 2), 0L))
        assertFalse(isCopyPlanAllowed(CopyPlan(1L, MAX_COPY_ITEMS + 1), 0L))
        assertFalse(isCopyPlanAllowed(CopyPlan(90L * 1024L * 1024L, 2), 100L * 1024L * 1024L))
        assertTrue(isCopyPlanAllowed(CopyPlan(0L, 2), 0L))
    }

    @Test
    fun persistedTreeGrantMustMatchUriAndAllowReadAndWrite() {
        val selected = Uri.parse("content://example/tree/primary%3ADocuments")
        assertTrue(hasRequiredPersistedTreeGrant(
            selected,
            listOf(PersistedTreeGrant(selected.toString(), true, true))
        ))
        assertFalse(hasRequiredPersistedTreeGrant(
            selected,
            listOf(PersistedTreeGrant(selected.toString(), true, false))
        ))
        assertFalse(hasRequiredPersistedTreeGrant(
            selected,
            listOf(PersistedTreeGrant("content://example/tree/other", true, true))
        ))
    }

}

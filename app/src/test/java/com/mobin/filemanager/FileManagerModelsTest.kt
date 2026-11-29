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
}

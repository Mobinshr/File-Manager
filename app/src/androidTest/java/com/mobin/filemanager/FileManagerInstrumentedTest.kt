package com.mobin.filemanager

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FileManagerInstrumentedTest {
    private lateinit var context: Context
    private lateinit var testRoot: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        testRoot = File(context.cacheDir, "file-manager-test-${UUID.randomUUID()}")
        assertTrue(testRoot.mkdirs())
    }

    @After
    fun tearDown() {
        testRoot.deleteRecursively()
    }

    @Test
    fun recursiveCopyPreservesNestedFileContentsAndProgress() {
        val source = File(testRoot, "source").apply { mkdirs() }
        val nested = File(source, "nested").apply { mkdirs() }
        File(nested, "notes.txt").writeText("سلام از فایل‌منیجر")
        val destination = File(testRoot, "destination").apply { mkdirs() }
        var lastProgress = CopyProgress(0L, 0L, 0, 0)

        val copied = copyDocument(
            context,
            DocumentFile.fromFile(source),
            DocumentFile.fromFile(destination),
            onProgress = { lastProgress = it }
        )

        assertNotNull(copied)
        assertEquals("سلام از فایل‌منیجر", File(destination, "source/nested/notes.txt").readText())
        assertTrue(lastProgress.fraction >= 0f)
        assertEquals(3, lastProgress.itemsCompleted)
    }

    @Test
    fun cancellingLargeCopyRemovesPartialDestinationAndKeepsSource() {
        val source = File(testRoot, "large.bin")
        source.writeBytes(ByteArray(8 * 1024 * 1024) { (it % 251).toByte() })
        val destination = File(testRoot, "destination").apply { mkdirs() }
        val cancellation = CopyCancellation()

        val copied = copyDocument(
            context,
            DocumentFile.fromFile(source),
            DocumentFile.fromFile(destination),
            cancellation
        ) { progress ->
            if (progress.bytesCompleted >= 256L * 1024L) cancellation.cancel()
        }

        assertEquals(null, copied)
        assertTrue(source.exists())
        assertEquals(0, destination.listFiles().orEmpty().size)
    }

    @Test
    fun safeEditorSaveReplacesOnlyAfterVerifiedTemporaryWrite() {
        val targetFile = File(testRoot, "sample.txt").apply { writeText("نسخه قبلی") }
        val target = DocumentFile.fromFile(targetFile)

        assertTrue("Safe text replacement should succeed for local file URIs", safeReplaceTextDocument(context, target, "نسخه جدید و تأییدشده"))
        assertEquals("sample.txt", targetFile.name)
        assertEquals("نسخه جدید و تأییدشده", targetFile.readText(Charsets.UTF_8))
        assertTrue(testRoot.listFiles().orEmpty().none {
            it.name.contains("mobin-tmp") || it.name.contains("mobin-backup")
        })
    }

    @Test
    fun zipArchiveCanBeCreatedAndExtractedWithFileUris() {
        val source = File(testRoot, "source").apply { mkdirs() }
        File(source, "hello.txt").writeText("zip round trip")
        val destination = File(testRoot, "destination").apply { mkdirs() }

        val archive = createZipArchive(
            context,
            listOf(DocumentFile.fromFile(source)),
            DocumentFile.fromFile(destination),
            "test.zip"
        )
        assertNotNull(archive)
        assertEquals("test.zip", archive!!.name)

        val extracted = extractZipArchive(
            context,
            archive!!,
            DocumentFile.fromFile(destination)
        )
        assertNotNull(extracted)
        assertEquals("test", extracted!!.first.name)
        assertEquals("zip round trip", File(extracted.first.uri.path!!, "source/hello.txt").readText())
    }

    @Test
    fun recursiveDeleteRemovesNestedFiles() {
        val folder = File(testRoot, "folder").apply { mkdirs() }
        File(folder, "nested.txt").writeText("delete me")

        assertTrue(deleteDocumentTree(DocumentFile.fromFile(folder)))
        assertFalse(folder.exists())
    }
}

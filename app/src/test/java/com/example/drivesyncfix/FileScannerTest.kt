package com.example.drivesyncfix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileScannerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun writeNonEmptyFile(root: File, relativePath: String, content: String = "data"): File {
        val file = File(root, relativePath)
        file.parentFile?.mkdirs()
        file.writeText(content)
        return file
    }

    @Test
    fun `scans valid nested files and computes accurate relative paths`() {
        val root = tempFolder.newFolder("root")
        writeNonEmptyFile(root, "photo.jpg")
        writeNonEmptyFile(root, "2026/vacation/clip.mp4")

        val results = FileScanner().scan(root)
        val relativePaths = results.map { it.relativePath }.toSet()

        assertEquals(setOf("photo.jpg", "2026/vacation/clip.mp4"), relativePaths)
    }

    @Test
    fun `skips zero byte files`() {
        val root = tempFolder.newFolder("empty_test")
        writeNonEmptyFile(root, "valid.txt", "hello")
        val zeroByte = File(root, "empty.txt")
        zeroByte.createNewFile()

        val results = FileScanner().scan(root)

        assertEquals(listOf("valid.txt"), results.map { it.relativePath })
    }

    @Test
    fun `excludes hidden directories exact cache directories and nested system segments`() {
        val root = tempFolder.newFolder("dirs_test")
        writeNonEmptyFile(root, "DCIM/IMG_001.jpg")
        writeNonEmptyFile(root, "Android/media/WhatsApp/voice.opus")
        writeNonEmptyFile(root, "Android/data/com.example/state.json")
        writeNonEmptyFile(root, "Android/obb/com.game/main.obb")
        writeNonEmptyFile(root, "WhatsApp/Cache/cached.bin")
        writeNonEmptyFile(root, ".thumbnails/thumb1.jpg")
        writeNonEmptyFile(root, "node_modules/pkg/index.js")
        writeNonEmptyFile(root, "sub/cache/temp.dat")

        val results = FileScanner().scan(root)
        val relativePaths = results.map { it.relativePath }.toSet()

        assertTrue(relativePaths.contains("DCIM/IMG_001.jpg"))
        assertTrue("Android/media must remain included", relativePaths.contains("Android/media/WhatsApp/voice.opus"))
        assertFalse(relativePaths.contains("Android/data/com.example/state.json"))
        assertFalse(relativePaths.contains("Android/obb/com.game/main.obb"))
        assertFalse(relativePaths.contains("WhatsApp/Cache/cached.bin"))
        assertFalse(relativePaths.contains(".thumbnails/thumb1.jpg"))
        assertFalse(relativePaths.contains("node_modules/pkg/index.js"))
        assertFalse(relativePaths.contains("sub/cache/temp.dat"))
    }

    @Test
    fun `excludes hidden files excluded extensions case insensitively and thumbdata`() {
        val root = tempFolder.newFolder("ext_test")
        writeNonEmptyFile(root, "report.pdf")
        writeNonEmptyFile(root, ".hidden_file")
        writeNonEmptyFile(root, "draft.tmp")
        writeNonEmptyFile(root, "archive.TMP")
        writeNonEmptyFile(root, "download.crdownload")
        writeNonEmptyFile(root, "folder.nomedia")
        writeNonEmptyFile(root, "thumbdata3--1967290299")

        val results = FileScanner().scan(root)

        assertEquals(listOf("report.pdf"), results.map { it.relativePath })
    }

    @Test
    fun `applies custom excluded directories and custom file extensions`() {
        val root = tempFolder.newFolder("custom_test")
        writeNonEmptyFile(root, "Docs/notes.md")
        writeNonEmptyFile(root, "Screenshots/shot1.png")
        writeNonEmptyFile(root, "Media/Private/secret.jpg")
        writeNonEmptyFile(root, "Backups/archive.zip")
        writeNonEmptyFile(root, "Backups/image.RAW")

        val scanner = FileScanner(
            excludedDirNames = FileScanner.DEFAULT_EXCLUDED_DIRS + setOf("Screenshots", "Media/Private"),
            excludedExtensions = FileScanner.DEFAULT_EXCLUDED_EXTENSIONS + setOf("zip", "raw")
        )

        val results = scanner.scan(root)

        assertEquals(listOf("Docs/notes.md"), results.map { it.relativePath })
    }
}

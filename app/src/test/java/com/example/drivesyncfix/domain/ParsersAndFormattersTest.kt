package com.example.drivesyncfix.domain

import com.example.drivesyncfix.data.SyncSettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class ParsersAndFormattersTest {

    // ═══════ TransferSlotParser ═══════

    @Test
    fun `encodes and parses active transfer slot accurately`() {
        val encoded = TransferSlotParser.encodeSlot("video_4k.mp4", 512L, 1024L)
        val parsed = TransferSlotParser.parseSlot(2, encoded)

        assertNotNull(parsed)
        assertEquals(2, parsed!!.slotIndex)
        assertEquals("video_4k.mp4", parsed.fileName)
        assertEquals(512L, parsed.bytesUploaded)
        assertEquals(1024L, parsed.totalBytes)
        assertEquals(50, parsed.progressPercent)
        assertEquals(0.5f, parsed.progressFraction, 0.001f)
    }

    @Test
    fun `parses file names that contain pipe characters`() {
        val encoded = TransferSlotParser.encodeSlot("clip|part1|final.mp4", 250L, 1000L)
        val parsed = TransferSlotParser.parseSlot(0, encoded)

        assertNotNull(parsed)
        assertEquals("clip|part1|final.mp4", parsed!!.fileName)
        assertEquals(25, parsed.progressPercent)
    }

    @Test
    fun `returns null for blank or malformed slot payloads`() {
        assertNull(TransferSlotParser.parseSlot(0, null))
        assertNull(TransferSlotParser.parseSlot(0, ""))
        assertNull(TransferSlotParser.parseSlot(0, "onlyname"))
        assertNull(TransferSlotParser.parseSlot(0, "file.txt|notanumber|100"))
        assertNull(TransferSlotParser.parseSlot(0, "|100|200"))
    }

    @Test
    fun `handles zero total bytes without division by zero`() {
        val slot = TransferSlotParser.parseSlot(1, "empty.bin|0|0")
        assertNotNull(slot)
        assertEquals(0, slot!!.progressPercent)
        assertEquals(0f, slot.progressFraction, 0.0001f)
    }

    // ═══════ FormatUtils ═══════

    @Test
    fun `formats file sizes across B KB MB GB boundaries`() {
        assertEquals("0 B", FormatUtils.formatFileSize(-10L))
        assertEquals("512 B", FormatUtils.formatFileSize(512L))
        assertEquals("1 KB", FormatUtils.formatFileSize(1024L))
        assertEquals("512 KB", FormatUtils.formatFileSize(512L * 1024L))
        assertEquals("1.5 MB", FormatUtils.formatFileSize((1.5 * 1024 * 1024).toLong()))
        assertEquals("2.25 GB", FormatUtils.formatFileSize((2.25 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun `formats interval labels and timestamps`() {
        assertEquals("Every 1h", FormatUtils.formatIntervalLabel(1))
        assertEquals("Every 6h", FormatUtils.formatIntervalLabel(6))
        assertEquals("Every 24h", FormatUtils.formatIntervalLabel(24))

        val now = 1_700_000_000_000L
        val recent = FormatUtils.formatLogTimestamp(now - 60_000L, now = now, locale = Locale.US)
        val older = FormatUtils.formatLogTimestamp(now - 3 * 24 * 60 * 60 * 1000L, now = now, locale = Locale.US)
        assertEquals(5, recent.length) // HH:mm
        assertEquals(true, older.contains(",")) // MMM d, HH:mm
    }

    // ═══════ TreeUriParser pure helpers ═══════

    @Test
    fun `parses primary and external volume storage document ids`() {
        assertEquals(
            "/storage/emulated/0",
            TreeUriParser.parseExternalStorageDocId("primary:", "/storage/emulated/0")
        )
        assertEquals(
            "/storage/emulated/0/DCIM/Camera",
            TreeUriParser.parseExternalStorageDocId("primary:DCIM/Camera", "/storage/emulated/0")
        )
        assertEquals(
            "/storage/ABCD-1234/Backups",
            TreeUriParser.parseExternalStorageDocId("ABCD-1234:Backups", "/storage/emulated/0")
        )
        assertNull(TreeUriParser.parseExternalStorageDocId("   ", "/storage/emulated/0"))
    }

    @Test
    fun `parses downloads raw document ids and uri paths`() {
        assertEquals(
            "/storage/emulated/0/Download/Invoices",
            TreeUriParser.parseDownloadsRawDocId("raw:/storage/emulated/0/Download/Invoices")
        )
        assertEquals(
            "/storage/emulated/0/Download",
            TreeUriParser.parseDownloadsRawDocId("/storage/emulated/0/Download")
        )
        assertNull(TreeUriParser.parseDownloadsRawDocId("msf:12345"))

        assertEquals(
            "primary:Documents",
            TreeUriParser.extractDocIdFromUriPath("/tree/primary:Documents/document/primary:Documents")
        )
        assertEquals(
            "primary:Pictures",
            TreeUriParser.extractDocIdFromUriPath("/document/primary:Pictures")
        )
        assertNull(TreeUriParser.extractDocIdFromUriPath("/other/path"))
    }

    // ═══════ Exclusion rule normalization ═══════

    @Test
    fun `normalizes custom excluded folder names and extensions`() {
        assertEquals("Media/Private", SyncSettingsRepository.normalizeExcludedDir(" /Media/Private/ "))
        assertNull(SyncSettingsRepository.normalizeExcludedDir("  ///  "))

        assertEquals("zip", SyncSettingsRepository.normalizeExcludedExtension(" .ZIP "))
        assertEquals("raw", SyncSettingsRepository.normalizeExcludedExtension("RAW"))
        assertNull(SyncSettingsRepository.normalizeExcludedExtension(" ... "))
    }

    @Test
    fun `formats sha1 digest bytes as uppercase colon separated hex`() {
        val sample = byteArrayOf(0xCA.toByte(), 0x4A, 0x05, 0x0F, 0xFF.toByte())
        assertEquals("CA:4A:05:0F:FF", com.example.drivesyncfix.AuthManager.formatSha1Bytes(sample))
    }
}

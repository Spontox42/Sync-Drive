package com.example.drivesyncfix.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveLinkParserTest {

    @Test
    fun `extracts folder id from standard drive folder share url`() {
        val url = "https://drive.google.com/drive/folders/1A2B3C_xyz-987?usp=sharing"
        assertEquals("1A2B3C_xyz-987", DriveLinkParser.extractDriveFolderId(url))
    }

    @Test
    fun `extracts folder id from multi-account drive url with fragment`() {
        val url = "https://drive.google.com/drive/u/0/folders/AbCdEf_12345#details"
        assertEquals("AbCdEf_12345", DriveLinkParser.extractDriveFolderId(url))
    }

    @Test
    fun `extracts folder id from open query parameter url`() {
        val url = "https://drive.google.com/open?id=9988_folder-ID&authuser=0"
        assertEquals("9988_folder-ID", DriveLinkParser.extractDriveFolderId(url))
    }

    @Test
    fun `preserves raw folder id and trims whitespace and query fragments`() {
        assertEquals("1AbC_dEf-123", DriveLinkParser.extractDriveFolderId("  1AbC_dEf-123  "))
        assertEquals("1AbC_dEf-123", DriveLinkParser.extractDriveFolderId("1AbC_dEf-123?usp=drive_link"))
    }

    @Test
    fun `returns empty string for blank input or bare domain url`() {
        assertEquals("", DriveLinkParser.extractDriveFolderId(""))
        assertEquals("", DriveLinkParser.extractDriveFolderId("   "))
        assertEquals("", DriveLinkParser.extractDriveFolderId("https://drive.google.com/drive/folders/"))
        assertEquals("", DriveLinkParser.extractDriveFolderId("https://drive.google.com"))
    }

    @Test
    fun `validates drive folder ids`() {
        assertTrue(DriveLinkParser.isValidDriveFolderId("1A2B3C_xyz-09"))
        assertFalse(DriveLinkParser.isValidDriveFolderId(""))
        assertFalse(DriveLinkParser.isValidDriveFolderId("invalid id with spaces"))
        assertFalse(DriveLinkParser.isValidDriveFolderId("https://drive.google.com"))
    }
}

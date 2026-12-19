package com.jmussel.chessgame.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * This installation's settings stay on it (`D108`, amended 2026-12-17): the settings DataStore
 * is excluded from Auto Backup before Android 12, and from cloud backup and device transfer
 * after. The excluded path is built from the store's own name, so renaming the store without
 * the rules fails here.
 */
class SettingsBackupRulesTest {
    private val settingsFile = preferencesStoreFile(SETTINGS_STORE_NAME)

    /** Unit tests run in the module directory. */
    private fun rules(name: String): Element =
        DocumentBuilderFactory
            .newInstance()
            .newDocumentBuilder()
            .parse(File("src/main/res/xml/$name"))
            .documentElement

    private fun Element.excludedFiles(): Set<String> {
        val excludes = getElementsByTagName("exclude")
        return (0 until excludes.length)
            .map { excludes.item(it) as Element }
            .filter { it.getAttribute("domain") == "file" }
            .map { it.getAttribute("path") }
            .toSet()
    }

    private fun Element.section(tag: String): Element = getElementsByTagName(tag).item(0) as Element

    @Test
    fun theStoreFileIsWhereDataStoreKeepsAStoreOfThatName() {
        assertEquals("datastore/settings.preferences_pb", settingsFile)
    }

    @Test
    fun autoBackupBeforeAndroid12ExcludesTheSettings() {
        assertTrue(settingsFile in rules("backup_rules.xml").excludedFiles())
    }

    @Test
    fun cloudBackupExcludesTheSettings() {
        assertTrue(settingsFile in rules("data_extraction_rules.xml").section("cloud-backup").excludedFiles())
    }

    @Test
    fun deviceTransferExcludesTheSettings() {
        assertTrue(settingsFile in rules("data_extraction_rules.xml").section("device-transfer").excludedFiles())
    }
}

package com.jmussel.chessgame.auth

import com.jmussel.chessgame.settings.preferencesStoreFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The sign-in session stays on this installation (`D114`): the session DataStore is excluded
 * from Auto Backup before Android 12, and from cloud backup and device transfer after. The
 * excluded path is built from the store's own name, so renaming the store without the rules
 * fails here.
 */
class SessionBackupRulesTest {
    private val sessionFile = preferencesStoreFile(SESSION_STORE_NAME)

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
    fun theStoreFileIsWhereDataStoreKeepsTheSession() {
        assertEquals("datastore/anonymous_session.preferences_pb", sessionFile)
    }

    @Test
    fun autoBackupBeforeAndroid12ExcludesTheSession() {
        assertTrue(sessionFile in rules("backup_rules.xml").excludedFiles())
    }

    @Test
    fun cloudBackupExcludesTheSession() {
        assertTrue(sessionFile in rules("data_extraction_rules.xml").section("cloud-backup").excludedFiles())
    }

    @Test
    fun deviceTransferExcludesTheSession() {
        assertTrue(sessionFile in rules("data_extraction_rules.xml").section("device-transfer").excludedFiles())
    }
}

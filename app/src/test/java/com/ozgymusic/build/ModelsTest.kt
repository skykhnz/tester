package com.ozgymusic.build

import org.junit.Assert.*
import org.junit.Test

class ModelsTest {
    @Test fun buildModesRemainExclusiveWithoutDroppingOtherSections() {
        assertEquals(setOf("articles-fast", "news"), toggleSection(setOf("articles", "news"), "articles-fast"))
        assertEquals(setOf("tool-last"), toggleSection(setOf("all"), "tool-last"))
        assertEquals(setOf("all"), toggleSection(setOf("videos", "news"), "all"))
        assertEquals(emptySet<String>(), toggleSection(setOf("videos"), "videos"))
    }
    @Test fun serverAddressRejectsCredentialAndRedirectTraps() {
        assertEquals("https://pc.example.ts.net", validatedBase(" https://pc.example.ts.net/ "))
        listOf("http://pc.example.ts.net", "https://user:secret@pc.example.ts.net", "https://pc.example.ts.net/path", "https://pc.example.ts.net?q=x", "https://pc.example.ts.net#fragment").forEach {
            assertTrue(runCatching { validatedBase(it) }.isFailure)
        }
    }
    @Test fun errorsOnlyKeepsTracebackContextAndDoesNotDiscardFullOutput() {
        val parsed = parseLog("Running sample.py\nordinary detail\nTraceback (most recent call last):\n  File \"sample.py\", line 1\nValueError: broken\n")
        val errors = filteredLog(parsed, LogMode.ERRORS, "").joinToString("\n") { it.text }
        assertTrue(errors.contains("File \"sample.py\""))
        assertTrue(errors.contains("ValueError"))
        assertFalse(errors.contains("ordinary detail"))
        assertTrue(filteredLog(parsed, LogMode.FULL, "ordinary").size == 1)
    }
    @Test fun progressIsReadableAndPageWritesDoNotEraseItemPercentage() {
        val parsed = parseLog("@@BUILD_PROGRESS:{\"kind\":\"item\",\"label\":\"Articles: Example\",\"completed\":2,\"total\":10}\n@@BUILD_PROGRESS:{\"kind\":\"page\",\"label\":\"Writing Example\"}")
        assertEquals(.2f, parsed.progress!!.fraction!!, .0001f)
        assertTrue(parsed.lines[0].text.contains("20%"))
        assertFalse(parsed.lines[0].text.contains("@@"))
    }
    @Test fun emptyAndMalformedProgressDoNotCrashLogViewer() {
        assertNotNull(parseLog(""))
        assertNotNull(parseLog("@@BUILD_PROGRESS:invalid"))
    }
    @Test fun savedWorkflowsRejectConflictingOrUnknownSections() {
        assertTrue(validSections(setOf("article-last", "sitemap")))
        assertFalse(validSections(setOf("all", "news")))
        assertFalse(validSections(setOf("tools", "tool-last")))
        assertFalse(validSections(setOf("shell-command")))
        assertFalse(validSections(emptySet()))
    }
    @Test fun notificationTypesFollowActualOutcomesAndOperationKinds() {
        fun job(action: String, status: String) = Job("id",action,status,"",0.0,1.0,null,"")
        assertEquals(NoticeType.BUILD_SUCCESS,noticeType(job("build","success")))
        assertEquals(NoticeType.PUBLISH_SUCCESS,noticeType(job("build_deploy","success")))
        assertEquals(NoticeType.MAINTENANCE_SUCCESS,noticeType(job("sync","success")))
        assertEquals(NoticeType.FAILURE,noticeType(job("deploy","failed")))
        assertEquals(NoticeType.CANCELLED,noticeType(job("build","cancelled")))
        assertNull(noticeType(job("build","running")))
        assertFalse(NoticeType.CONNECTION.name in NoticeSettings().types)
    }
}

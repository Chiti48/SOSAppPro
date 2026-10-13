package com.sosapppro.domain

import com.sosapppro.chat.parseChatInvite
import org.junit.Assert.*
import org.junit.Test

class ChatInvitesTest {
    private val id = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"
    @Test fun acceptsCodesAndSharedTextWithoutTruncating() {
        assertEquals(id, parseChatInvite(id.uppercase()))
        assertEquals(id, parseChatInvite("เข้าร่วม SOSAppPro\n$id\nรหัสเชิญสำหรับคุณ"))
        assertEquals(id, parseChatInvite("sosapppro://chat/$id"))
        assertEquals(id, parseChatInvite("\u200B$id\uFEFF"))
    }
    @Test fun refusesAmbiguousOrInvalidInvitations() {
        for (invalid in listOf("", "123456", "x", "$id $id", "a$id", id.dropLast(1)))
            assertTrue(invalid, runCatching { parseChatInvite(invalid) }.isFailure)
    }
}

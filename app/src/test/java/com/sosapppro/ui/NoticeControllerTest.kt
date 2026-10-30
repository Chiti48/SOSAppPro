package com.sosapppro.ui

import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NoticeControllerTest {
    @Test fun repeatedBackgroundFailuresDoNotRestartOrQueuePopups() = runTest {
        val host = SnackbarHostState()
        val controller = NoticeController(host, backgroundScope) { testScheduler.currentTime }
        controller.show("เตรียมไฟล์ไม่ได้", background = true)
        runCurrent()
        val original = host.currentSnackbarData
        repeat(20) { controller.show("เตรียมไฟล์ไม่ได้", background = true) }
        runCurrent()
        assertSame(original, host.currentSnackbarData)
        original!!.dismiss()
        runCurrent()
        controller.show("รับแชตไม่ได้", background = true)
        runCurrent()
        assertNull(host.currentSnackbarData)
        testScheduler.advanceTimeBy(60_000)
        controller.show("เตรียมไฟล์ไม่ได้", background = true)
        runCurrent()
        assertEquals("เตรียมไฟล์ไม่ได้", host.currentSnackbarData?.visuals?.message)
    }

    @Test fun userActionReplacesBackgroundAndLatestActionWinsWithoutBacklog() = runTest {
        val host = SnackbarHostState()
        val controller = NoticeController(host, backgroundScope) { testScheduler.currentTime }
        controller.show("รับข้อมูลไม่ได้", background = true)
        runCurrent()
        controller.show("บันทึก SOS แล้ว")
        runCurrent()
        assertEquals("บันทึก SOS แล้ว", host.currentSnackbarData?.visuals?.message)
        controller.show("อัปเดตพิกัดแล้ว")
        runCurrent()
        assertEquals("อัปเดตพิกัดแล้ว", host.currentSnackbarData?.visuals?.message)
        host.currentSnackbarData!!.dismiss()
        runCurrent()
        assertNull(host.currentSnackbarData)
    }

    @Test fun backgroundCannotInterruptUserActionEvenAfterCooldown() = runTest {
        val host = SnackbarHostState()
        val controller = NoticeController(host, backgroundScope) { testScheduler.currentTime }
        controller.show("บันทึกแล้ว")
        runCurrent()
        testScheduler.advanceTimeBy(60_000)
        controller.show("รับข้อมูลไม่ได้", background = true)
        runCurrent()
        assertEquals("บันทึกแล้ว", host.currentSnackbarData?.visuals?.message)
        host.currentSnackbarData!!.dismiss()
        runCurrent()
        assertNull(host.currentSnackbarData)
    }

    @Test fun duplicateDoesNotExtendLifetimeButLaterExplicitRetryGetsFeedback() = runTest {
        val host = SnackbarHostState()
        val controller = NoticeController(host, backgroundScope) { testScheduler.currentTime }
        controller.show("บันทึกแล้ว")
        runCurrent()
        val original = host.currentSnackbarData
        testScheduler.advanceTimeBy(1_000)
        controller.show("บันทึกแล้ว")
        runCurrent()
        assertSame(original, host.currentSnackbarData)
        original!!.dismiss()
        runCurrent()
        controller.show("บันทึกแล้ว")
        runCurrent()
        assertNull(host.currentSnackbarData)
        testScheduler.advanceTimeBy(2_000)
        controller.show("บันทึกแล้ว")
        runCurrent()
        assertNotNull(host.currentSnackbarData)
    }

    @Test fun leavingScreenClearsPendingAndVisibleFeedbackAndSessionResetClearsCooldown() = runTest {
        val host = SnackbarHostState()
        val controller = NoticeController(host, backgroundScope) { testScheduler.currentTime }
        controller.show("รับข้อมูลไม่ได้", background = true)
        controller.dismiss()
        runCurrent()
        assertNull(host.currentSnackbarData)
        controller.reset()
        controller.show("รับข้อมูลไม่ได้", background = true)
        runCurrent()
        assertNotNull(host.currentSnackbarData)
        controller.reset()
        runCurrent()
        assertNull(host.currentSnackbarData)
    }
}

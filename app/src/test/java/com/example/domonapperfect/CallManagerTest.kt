package com.example.domonapperfect

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CallManagerTest {

    @Before
    fun setUp() {
        CallManager.rejectCall()
    }

    @After
    fun tearDown() {
        CallManager.rejectCall()
    }

    @Test
    fun setIncomingCall_setsAndClearsState() {
        val creds = SipCredentials(
            account = "sip-1",
            password = "secret",
            domain = "sip.example.com",
            port = "5060"
        )
        CallManager.setIncomingCall(
            doorId = "door-1",
            callId = "call-1",
            address = "ул. Тестовая, д. 1",
            webrtcVideoUrl = "https://example.com/whep",
            sipCredentials = creds
        )
        assertEquals("door-1", CallManager.incomingCall.value?.doorId)
        assertEquals("call-1", CallManager.incomingCall.value?.callId)
        assertEquals("ул. Тестовая, д. 1", CallManager.incomingCall.value?.address)
        assertEquals(creds, CallManager.incomingCall.value?.sipCredentials)

        CallManager.acceptCall()
        assertNull(CallManager.incomingCall.value)
    }

    @Test
    fun markDoorOpened_suppressesRepeatedIncomingCallForSameDoor() {
        CallManager.markDoorOpened("door-recent")
        assertTrue(CallManager.isRecentlyOpened("door-recent"))
        assertFalse(CallManager.isRecentlyOpened("other-door"))

        CallManager.setIncomingCall(doorId = "door-recent", callId = "call-2")
        assertNull(CallManager.incomingCall.value)
    }
}

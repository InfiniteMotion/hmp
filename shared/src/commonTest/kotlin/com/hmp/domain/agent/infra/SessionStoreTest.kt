package com.hmp.domain.agent.infra

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * SessionStore（M4-T3，2026-11-14 收窄）判据：只负责会话 id 生命周期。
 *
 * 消息历史 / 挂起确认已分别由 `agent_message` 表与 `ConfirmBridge` 承担，
 * 不再在这里造第二份内存真源。
 */
class SessionStoreTest {

    @Test
    fun inactive_beforeFirstStart() {
        val store = SessionStore()

        assertFalse(store.isActive(), "从未 startNewSession 时不活跃")
        assertNull(store.currentSessionId())
    }

    @Test
    fun startNewSession_returnsIncrementingIds() {
        val store = SessionStore()

        assertEquals(1L, store.startNewSession(), "首个会话 id 从 1 起")
        assertTrue(store.isActive())
        assertEquals(2L, store.startNewSession(), "再次开会话 id 自增")
        assertEquals(2L, store.currentSessionId())
    }

    @Test
    fun clear_resetsSession() {
        val store = SessionStore()
        store.startNewSession()

        store.clear()

        assertFalse(store.isActive())
        assertNull(store.currentSessionId())
    }
}

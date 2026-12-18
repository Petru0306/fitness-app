package com.odyssey.fitnessapp.ui

import com.odyssey.fitnessapp.ui.components.UndoState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

/** The undo offer behind "Ai șters … · Anulează". */
@OptIn(ExperimentalCoroutinesApi::class)
class UndoStateTest {
    @Test
    fun undoRestoresOnceAndClosesTheOffer() = runTest {
        val undo = UndoState(this)
        var restored = 0
        undo.offer("Ai șters Banana") { restored++ }
        val offer = undo.offer.value!!
        assertEquals("Ai șters Banana", offer.message)

        undo.undo(offer)
        undo.undo(offer) // a double tap
        advanceUntilIdle()

        assertEquals(1, restored)
        assertNull(undo.offer.value)
    }

    @Test
    fun anExpiredOfferCannotRestore() = runTest {
        val undo = UndoState(this)
        var restored = 0
        undo.offer("a") { restored++ }
        val offer = undo.offer.value!!

        undo.expire(offer)
        undo.undo(offer)
        advanceUntilIdle()

        assertNull(undo.offer.value)
        assertEquals(0, restored)
    }

    @Test
    fun aSecondDeletionReplacesTheFirstAndOutlivesItsTimeout() = runTest {
        val undo = UndoState(this)
        val restored = mutableListOf<String>()
        undo.offer("a") { restored += "a" }
        val first = undo.offer.value!!
        undo.offer("b") { restored += "b" }
        val second = undo.offer.value!!

        undo.expire(first)
        assertSame(second, undo.offer.value)
        undo.undo(first)
        undo.undo(second)
        advanceUntilIdle()

        assertEquals(listOf("b"), restored)
    }
}

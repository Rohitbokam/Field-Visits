package com.rohit.fieldvisits

import org.junit.Assert.*
import org.junit.Test

class VisitSyncTest {
    private class MemoryQueue(visit: Visit) : VisitQueue {
        var visit = visit
        override fun unsynced() = listOf(visit).filter { it.state != SyncState.SYNCED }
        override fun setState(id: String, state: SyncState) {
            require(visit.id == id)
            visit = visit.copy(state = state)
        }
    }
    private fun sample() = Visit("id-1", "Corner Market", "Order placed", "Revisit Tuesday", 100)

    @Test fun offlineFailureKeepsVisitThenRetrySyncs() {
        val queue = MemoryQueue(sample())
        var online = false
        var sends = 0
        val worker = VisitSync(queue, VisitEndpoint { sends++; online })
        assertEquals(0, worker.retry())
        assertEquals(SyncState.FAILED, queue.visit.state)
        assertEquals("Corner Market", queue.visit.shop)
        online = true
        assertEquals(1, worker.retry())
        assertEquals(SyncState.SYNCED, queue.visit.state)
        assertEquals(0, worker.retry())
        assertEquals(2, sends)
    }

    @Test fun endpointExceptionDoesNotLoseVisit() {
        val queue = MemoryQueue(sample())
        val worker = VisitSync(queue, VisitEndpoint { throw IllegalStateException("Network unavailable") })
        assertEquals(0, worker.retry())
        assertEquals(SyncState.FAILED, queue.visit.state)
        assertEquals(sample().note, queue.visit.note)
    }
}

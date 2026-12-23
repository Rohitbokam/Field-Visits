package com.rohit.fieldvisits

enum class SyncState { PENDING, FAILED, SYNCED }

data class Visit(
    val id: String,
    val shop: String,
    val outcome: String,
    val note: String,
    val createdAt: Long,
    val state: SyncState = SyncState.PENDING
)

interface VisitQueue {
    fun unsynced(): List<Visit>
    fun setState(id: String, state: SyncState)
}

fun interface VisitEndpoint {
    fun send(visit: Visit): Boolean
}

class VisitSync(private val queue: VisitQueue, private val endpoint: VisitEndpoint) {
    fun retry(): Int {
        var synced = 0
        for (visit in queue.unsynced()) {
            val accepted = try {
                endpoint.send(visit)
            } catch (_: Exception) {
                false
            }
            queue.setState(visit.id, if (accepted) SyncState.SYNCED else SyncState.FAILED)
            if (accepted) synced++
        }
        return synced
    }
}

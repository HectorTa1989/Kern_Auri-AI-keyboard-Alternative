package com.kern.core.actions

enum class ProposalState { PENDING, AWAITING_PERMISSION, EXECUTING, DONE, FAILED, REJECTED, EXPIRED, BLOCKED }
enum class Permission { UNKNOWN, GRANTED, DENIED }
enum class Effect { EXECUTE, REQUEST_PERMISSION }
enum class ProposalEvent {
    SHOWN, HOLD_COMPLETED, HOLD_CANCELLED, REJECTED, SOURCE_ON, SOURCE_OFF, PERMISSION_GRANTED, PERMISSION_DENIED,
    EXECUTOR_OK, EXECUTOR_FAILED, BACKGROUNDED, RESUMED, RETRY, RESTARTED, EXPIRE,
}

/**
 * Implements spec/actions/lifecycle.md. The executor must be called if and only if [handle] returns [Effect.EXECUTE].
 * Pure logic: no Android types, no clock, no I/O.
 */
class ProposalLifecycle(
    permission: Permission = Permission.UNKNOWN,
    sourceEnabled: Boolean = true,
    state: ProposalState = ProposalState.PENDING,
) {
    var state: ProposalState = state
        private set
    var permission: Permission = permission
        private set
    var sourceEnabled: Boolean = sourceEnabled
        private set

    val isTerminal: Boolean
        get() = state in TERMINAL

    fun handle(e: ProposalEvent): Effect? {
        when (e) {
            ProposalEvent.SOURCE_ON -> { sourceEnabled = true; return null }
            ProposalEvent.SOURCE_OFF -> {
                sourceEnabled = false
                if (state == ProposalState.PENDING || state == ProposalState.AWAITING_PERMISSION) state = ProposalState.BLOCKED
                return null
            }
            ProposalEvent.PERMISSION_DENIED -> {
                permission = Permission.DENIED
                if (state == ProposalState.AWAITING_PERMISSION) state = ProposalState.BLOCKED
                return null
            }
            ProposalEvent.PERMISSION_GRANTED -> {
                permission = Permission.GRANTED
                if (state == ProposalState.AWAITING_PERMISSION) return if (sourceEnabled) startExecution() else { state = ProposalState.BLOCKED; null }
                return null
            }
            else -> {}
        }
        return when (state) {
            ProposalState.PENDING -> when (e) {
                ProposalEvent.HOLD_COMPLETED -> approve()
                ProposalEvent.REJECTED -> { state = ProposalState.REJECTED; null }
                ProposalEvent.EXPIRE -> { state = ProposalState.EXPIRED; null }
                else -> null
            }
            ProposalState.AWAITING_PERMISSION -> when (e) {
                ProposalEvent.REJECTED -> { state = ProposalState.REJECTED; null }
                ProposalEvent.EXPIRE -> { state = ProposalState.EXPIRED; null }
                ProposalEvent.RESTARTED -> { state = ProposalState.PENDING; null }
                else -> null
            }
            ProposalState.EXECUTING -> when (e) {
                ProposalEvent.EXECUTOR_OK -> { state = ProposalState.DONE; null }
                ProposalEvent.EXECUTOR_FAILED, ProposalEvent.RESTARTED -> { state = ProposalState.FAILED; null }
                else -> null
            }
            else -> null // terminal
        }
    }

    private fun approve(): Effect? {
        if (!sourceEnabled) { state = ProposalState.BLOCKED; return null }
        return when (permission) {
            Permission.GRANTED -> startExecution()
            Permission.DENIED -> { state = ProposalState.BLOCKED; null }
            Permission.UNKNOWN -> { state = ProposalState.AWAITING_PERMISSION; Effect.REQUEST_PERMISSION }
        }
    }

    private fun startExecution(): Effect { state = ProposalState.EXECUTING; return Effect.EXECUTE }

    companion object {
        val TERMINAL = setOf(ProposalState.DONE, ProposalState.FAILED, ProposalState.REJECTED, ProposalState.EXPIRED, ProposalState.BLOCKED)
    }
}

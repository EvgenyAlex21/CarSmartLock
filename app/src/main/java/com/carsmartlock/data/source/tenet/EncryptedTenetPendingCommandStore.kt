package com.carsmartlock.data.source.tenet

import com.carsmartlock.security.AndroidSecretVault

class EncryptedTenetPendingCommandStore(
    private val vault: AndroidSecretVault
) : TenetPendingCommandStore {
    override fun hasPendingCommand(): Boolean = when (vault.get(KEY)) {
        null -> false
        PENDING -> true
        else -> true // Unknown/corrupt state must fail closed.
    }

    override fun markPendingCommand() {
        vault.putDurable(KEY, PENDING)
    }

    override fun clearPendingCommand() {
        vault.removeDurable(KEY)
    }

    private companion object {
        const val KEY = "tenet_iov_pending_command_v1"
        const val PENDING = "pending"
    }
}

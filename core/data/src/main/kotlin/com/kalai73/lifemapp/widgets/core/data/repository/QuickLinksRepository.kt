package com.kalai73.lifemapp.widgets.core.data.repository

import com.kalai73.lifemapp.widgets.core.crypto.EncryptedField
import com.kalai73.lifemapp.widgets.core.data.api.DomainsApi
import com.kalai73.lifemapp.widgets.core.data.cache.CacheStore
import com.kalai73.lifemapp.widgets.core.model.Integrity
import com.kalai73.lifemapp.widgets.core.model.LifeMappJson
import com.kalai73.lifemapp.widgets.core.model.Shortcut
import com.kalai73.lifemapp.widgets.core.model.Shortcuts
import kotlinx.serialization.builtins.ListSerializer

/**
 * Persists per-domain quick links to `lm_life_domains` (`quick_links` / `encrypted_quick_links`),
 * updating the cached snapshot optimistically and rolling back on failure.
 */
class QuickLinksRepository(
    private val api: DomainsApi,
    private val cache: CacheStore,
    private val userId: suspend () -> String?,
    private val dataKey: suspend () -> String?,
) {
    /**
     * Replaces the quick links for [domainId] with [links] (normalized positions 0..n-1).
     * Throws [IllegalStateException] if encryption is enabled on the account and the device is locked.
     */
    suspend fun saveQuickLinks(domainId: String, links: List<Shortcut>) {
        val user = userId() ?: return
        val normalized = links
            .filter { it.url.isNotBlank() }
            .mapIndexed { index, link -> link.copy(position = index) }

        val snapshot = cache.current().snapshot
        val encryptionEnabled = snapshot?.settings?.encryptionEnabled == true
        val plainToStore: List<Shortcut>
        val encryptedToStore: String?
        if (encryptionEnabled) {
            val key = dataKey() ?: throw IllegalStateException("Encryption is locked")
            val json = LifeMappJson.encodeToString(ListSerializer(Shortcut.serializer()), normalized)
            plainToStore = emptyList()
            encryptedToStore = EncryptedField.encrypt(json, key)
        } else {
            plainToStore = normalized
            encryptedToStore = null
        }

        val previousSnapshot = snapshot
        updateCachedDomain(domainId, plainToStore, encryptedToStore)
        try {
            api.saveQuickLinks(user, domainId, plainToStore, encryptedToStore)
        } catch (e: Exception) {
            if (previousSnapshot != null) {
                cache.update { it.copy(snapshot = previousSnapshot) }
            }
            throw e
        }
    }

    private suspend fun updateCachedDomain(domainId: String, plain: List<Shortcut>, encrypted: String?) {
        cache.update { state ->
            val snap = state.snapshot ?: return@update state
            fun Integrity.updated(): Integrity =
                if (this.domainId == domainId) copy(quickLinks = plain, encryptedQuickLinks = encrypted) else this
            val isIntegrity = snap.integrity?.domainId == domainId ||
                snap.monthlyDomains.any { it.domainId == domainId && it.position == 1 }
            state.copy(
                snapshot = snap.copy(
                    integrity = snap.integrity?.updated(),
                    todayDomains = snap.todayDomains.map { it.updated() },
                    monthlyDomains = snap.monthlyDomains.map { it.updated() },
                    shortcuts = if (isIntegrity) Shortcuts(plain = plain, encrypted = encrypted) else snap.shortcuts,
                ),
            )
        }
    }
}

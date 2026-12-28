package com.kalai73.lifemapp.widgets.core.data

import com.kalai73.lifemapp.widgets.core.crypto.Aes
import com.kalai73.lifemapp.widgets.core.data.api.ClinicHistoryApi
import com.kalai73.lifemapp.widgets.core.data.api.DiaryApi
import com.kalai73.lifemapp.widgets.core.data.repository.ClinicHistoryRepository
import com.kalai73.lifemapp.widgets.core.data.repository.ClinicLoadResult
import com.kalai73.lifemapp.widgets.core.data.repository.DiaryRepository
import com.kalai73.lifemapp.widgets.core.model.ClinicHistoryData
import com.kalai73.lifemapp.widgets.core.model.ClinicHistoryRow
import com.kalai73.lifemapp.widgets.core.model.ClinicProfile
import com.kalai73.lifemapp.widgets.core.model.DiaryRow
import com.kalai73.lifemapp.widgets.core.model.EncryptedDiaryPayload
import com.kalai73.lifemapp.widgets.core.model.MedicationEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class DiaryAndClinicCryptoTest {
    private val testKey = Base64.getEncoder().encodeToString(ByteArray(32) { (it + 1).toByte() })

    @Test
    fun diaryUserDerivedKeyRoundTrips() {
        val repo = DiaryRepository(
            api = unsafeApi<DiaryApi>(),
            userId = { "user-123" },
            dataKey = { null },
            encryptionEnabled = { false },
        )
        val derived = repo.deriveUserDiaryKey("user-123")
        assertEquals(derived, repo.deriveUserDiaryKey("user-123"))

        val (cipher, meta) = repo.encryptPayload(EncryptedDiaryPayload(moodScore = 4, description = "Good day"), derived, "user_derived")
        val row = DiaryRow(id = "r1", userId = "user-123", entryDate = "2026-12-28", encryptedData = cipher, encryptionMetadata = meta)
        val (entry, locked) = repo.decryptRow(row, "user-123", e2eKey = null)
        assertFalse(locked)
        assertNotNull(entry)
        assertEquals(4, entry!!.moodScore)
        assertEquals("Good day", entry.description)
    }

    @Test
    fun diaryE2eLockedReturnsLockedFlag() {
        val repo = DiaryRepository(
            api = unsafeApi<DiaryApi>(),
            userId = { "user-123" },
            dataKey = { null },
            encryptionEnabled = { true },
        )
        val (cipher, meta) = repo.encryptPayload(EncryptedDiaryPayload(moodScore = 5, description = "Secret"), testKey, "e2e")
        val row = DiaryRow(id = "r2", userId = "user-123", entryDate = "2026-12-28", encryptedData = cipher, encryptionMetadata = meta)

        val (lockedEntry, locked) = repo.decryptRow(row, "user-123", e2eKey = null)
        assertTrue(locked)
        assertNull(lockedEntry)

        val (unlockedEntry, unlockedLocked) = repo.decryptRow(row, "user-123", e2eKey = testKey)
        assertFalse(unlockedLocked)
        assertEquals(5, unlockedEntry?.moodScore)
        assertEquals("Secret", unlockedEntry?.description)
    }

    @Test
    fun clinicHistoryRoundTripsPlaintextAndEncrypted() {
        val repo = ClinicHistoryRepository(
            api = unsafeApi<ClinicHistoryApi>(),
            userId = { "user-123" },
            dataKey = { testKey },
            encryptionEnabled = { true },
        )
        val sample = ClinicHistoryData(
            profile = ClinicProfile(bloodType = "O+", allergies = "Pollen"),
            medications = listOf(MedicationEntry(id = "m1", name = "Vitamin D", dosage = "1000 IU", status = "active")),
        )

        val (plainJson, plainMeta) = repo.encryptPayload(sample, key = null)
        assertTrue(plainMeta.plaintext == true)
        val plainRes = repo.decryptRow(ClinicHistoryRow(plainJson, plainMeta, null), key = null)
        assertTrue(plainRes is ClinicLoadResult.Ok)
        assertEquals(sample, (plainRes as ClinicLoadResult.Ok).data)

        val (encJson, encMeta) = repo.encryptPayload(sample, key = testKey)
        assertTrue(repo.decryptRow(ClinicHistoryRow(encJson, encMeta, null), key = null) is ClinicLoadResult.Locked)
        val encRes = repo.decryptRow(ClinicHistoryRow(encJson, encMeta, null), key = testKey)
        assertTrue(encRes is ClinicLoadResult.Ok)
        assertEquals(sample, (encRes as ClinicLoadResult.Ok).data)
    }

    @Suppress("UNCHECKED_CAST")
    private inline fun <reified T> unsafeApi(): T {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val f = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = f.get(null)
        val alloc = unsafeClass.getMethod("allocateInstance", Class::class.java)
        return alloc.invoke(unsafe, T::class.java) as T
    }
}

package com.kalai73.lifemapp.widgets.core.model

import kotlinx.serialization.Serializable

/** Mirror of lifeMappWeb/frontend/src/types/clinic-history.types.ts */
@Serializable
data class ClinicProfile(
    val bloodType: String = "",
    val allergies: String = "",
    val chronicConditions: String = "",
    val primaryDoctor: String = "",
    val emergencyContact: String = "",
    val notes: String = "",
)

@Serializable
data class MedicationEntry(
    val id: String,
    val name: String = "",
    val dosage: String = "",
    val frequency: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val prescribedBy: String = "",
    /** "active" | "paused" | "stopped" */
    val status: String = "active",
    val notes: String = "",
    val createdAt: String = "",
)

@Serializable
data class TreatmentEntry(
    val id: String,
    val title: String = "",
    /** "treatment" | "visit" | "procedure" | "therapy" | "vaccination" | "lab" */
    val category: String = "visit",
    val provider: String = "",
    val date: String = "",
    val endDate: String = "",
    /** "ongoing" | "completed" | "scheduled" */
    val status: String = "completed",
    val outcome: String = "",
    val notes: String = "",
    val createdAt: String = "",
)

@Serializable
data class SymptomEntry(
    val id: String,
    val name: String = "",
    /** 1–10 */
    val severity: Int = 5,
    val date: String = "",
    val duration: String = "",
    val triggers: String = "",
    /** "active" | "resolved" */
    val status: String = "active",
    val notes: String = "",
    val createdAt: String = "",
)

@Serializable
data class ClinicHistoryData(
    val profile: ClinicProfile = ClinicProfile(),
    val medications: List<MedicationEntry> = emptyList(),
    val treatments: List<TreatmentEntry> = emptyList(),
    val symptoms: List<SymptomEntry> = emptyList(),
)

@Serializable
data class ClinicEncryptionMetadata(
    val iv: String? = null,
    val tag: String? = null,
    val plaintext: Boolean? = null,
    val version: String = "1.0",
)

data class ClinicHistoryRow(
    val encryptedData: String,
    val metadata: ClinicEncryptionMetadata,
    val updatedAt: String?,
)

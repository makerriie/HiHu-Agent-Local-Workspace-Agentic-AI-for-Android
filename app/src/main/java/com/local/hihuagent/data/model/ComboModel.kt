package com.local.hihuagent.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Satu entri combo/model dari 9Router (endpoint GET /models).
 */
@Serializable
data class ComboModel(
    val id: String,
    val label: String = "",
    @SerialName("owned_by") val ownedBy: String? = null,
    val created: Long? = null,
) {
    val displayName: String
        get() = label.ifBlank { id }

    companion object {
        val BLANK: ComboModel = ComboModel(id = "")
    }
}

/**
 * Ringkasan run/tugas latar dari Hermes Agent (endpoint GET /runs).
 * Dipakai hanya saat Navigation Drawer terbuka.
 */
@Serializable
data class RunSummary(
    val id: String = "",
    val status: String = "unknown",
    val model: String? = null,
    val progress: String? = null,
    val title: String? = null,
    @SerialName("updated_at") val updatedAt: Long? = null,
) {
    val isActive: Boolean
        get() = status.lowercase() in ACTIVE_STATES

    companion object {
        private val ACTIVE_STATES = setOf(
            "running", "queued", "pending", "in_progress", "active", "streaming"
        )
    }
}

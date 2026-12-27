package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val CONTACT_SUBJECT_MIN = 3
const val CONTACT_SUBJECT_MAX = 100
const val CONTACT_MESSAGE_MIN = 10
const val CONTACT_MESSAGE_MAX = 1500
const val CONTACT_STATUS_SENT = "TERKIRIM"

enum class ContactCategory(
    val storedValue: String,
    val label: String,
) {
    PERTANYAAN("PERTANYAAN", "Pertanyaan"),
    SARAN("SARAN", "Saran"),
    BUG("BUG", "Laporan Bug"),
    LAINNYA("LAINNYA", "Lainnya");

    companion object {
        fun fromRaw(raw: String?): ContactCategory {
            return entries.firstOrNull { it.storedValue.equals(raw, ignoreCase = true) } ?: LAINNYA
        }
    }
}

@Keep
@IgnoreExtraProperties
data class ContactMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val senderName: String = "",
    val senderEmail: String = "",
    val subject: String = "",
    val message: String = "",
    val category: String = ContactCategory.PERTANYAAN.storedValue,
    val status: String = CONTACT_STATUS_SENT,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

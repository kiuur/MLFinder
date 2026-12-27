package com.example.data.repository

import com.example.data.remote.CONTACT_MESSAGE_MAX
import com.example.data.remote.CONTACT_MESSAGE_MIN
import com.example.data.remote.CONTACT_STATUS_SENT
import com.example.data.remote.CONTACT_SUBJECT_MAX
import com.example.data.remote.CONTACT_SUBJECT_MIN
import com.example.data.remote.ContactCategory
import com.example.data.remote.ContactMessage
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ContactMailRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
) {
    private fun messagesCollection(userId: String) =
        db.collection("users").document(userId).collection("contact_messages")

    fun messagesPath(userId: String): String = "users/$userId/contact_messages"

    fun observeMessages(userId: String): Flow<List<ContactMessage>> {
        return messagesCollection(userId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ContactMessage::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            }
    }

    suspend fun sendMessage(
        subject: String,
        message: String,
        category: ContactCategory,
    ): Result<Unit> {
        val currentUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("Silakan masuk dengan Google terlebih dahulu."))
        val userId = currentUser.uid
        val senderEmail = currentUser.email?.trim().orEmpty()
        if (senderEmail.isEmpty() || !senderEmail.contains("@")) {
            return Result.failure(IllegalStateException("Akun Google tidak memiliki alamat email yang valid."))
        }
        val senderName = (currentUser.displayName?.trim().takeUnless { it.isNullOrEmpty() }
            ?: senderEmail.substringBefore("@").ifBlank { "Pengguna MLFinder" })
            .take(80)

        val trimmedSubject = subject.trim()
        val trimmedMessage = message.trim()
        if (trimmedSubject.length < CONTACT_SUBJECT_MIN) {
            return Result.failure(IllegalArgumentException("Subjek minimal $CONTACT_SUBJECT_MIN karakter."))
        }
        if (trimmedSubject.length > CONTACT_SUBJECT_MAX) {
            return Result.failure(IllegalArgumentException("Subjek maksimal $CONTACT_SUBJECT_MAX karakter."))
        }
        if (trimmedMessage.length < CONTACT_MESSAGE_MIN) {
            return Result.failure(IllegalArgumentException("Isi pesan minimal $CONTACT_MESSAGE_MIN karakter."))
        }
        if (trimmedMessage.length > CONTACT_MESSAGE_MAX) {
            return Result.failure(IllegalArgumentException("Isi pesan maksimal $CONTACT_MESSAGE_MAX karakter."))
        }

        val docId = "msg_${UUID.randomUUID().toString().replace("-", "")}"
        val path = "${messagesPath(userId)}/$docId"
        val payload = hashMapOf<String, Any>(
            "userId" to userId,
            "senderName" to senderName,
            "senderEmail" to senderEmail,
            "subject" to trimmedSubject,
            "message" to trimmedMessage,
            "category" to category.storedValue,
            "status" to CONTACT_STATUS_SENT,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )

        return try {
            messagesCollection(userId).document(docId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(messageId: String): Result<Unit> {
        val userId = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Silakan masuk dengan Google terlebih dahulu."))
        val path = "${messagesPath(userId)}/$messageId"
        return try {
            messagesCollection(userId).document(messageId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

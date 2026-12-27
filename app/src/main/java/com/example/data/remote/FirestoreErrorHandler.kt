package com.example.data.remote

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE,
}

fun handleFirestoreError(
    exception: Exception,
    operationType: OperationType,
    path: String?,
) {
    val user = runCatching { Firebase.auth.currentUser }.getOrNull()
    val providerArray = JSONArray().apply {
        user?.providerData?.forEach { info ->
            put(
                JSONObject().apply {
                    put("providerId", info.providerId)
                    put("email", info.email)
                },
            )
        }
    }
    val authInfo = JSONObject().apply {
        put("userId", user?.uid)
        put("email", user?.email)
        put("emailVerified", user?.isEmailVerified)
        put("isAnonymous", user?.isAnonymous)
        put("tenantId", user?.tenantId)
        put("providerInfo", providerArray)
    }
    val payload = JSONObject().apply {
        put("error", exception.message ?: exception.javaClass.simpleName)
        put("operationType", operationType.name)
        put("path", path)
        put("authInfo", authInfo)
    }
    Log.e("FirestoreError", payload.toString(), exception)
}

fun formatFirestoreErrorMessage(exception: Exception): String {
    val fsCode = (exception as? FirebaseFirestoreException)?.code
    return when (fsCode) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "Akses ditolak. Pastikan kamu sudah masuk dengan akun Google yang valid."
        FirebaseFirestoreException.Code.UNAUTHENTICATED ->
            "Sesi login telah berakhir. Silakan masuk kembali dengan Google."
        FirebaseFirestoreException.Code.UNAVAILABLE ->
            "Server sedang tidak dapat dijangkau. Periksa koneksi internetmu lalu coba lagi."
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
            "Waktu permintaan habis. Silakan coba lagi."
        FirebaseFirestoreException.Code.INVALID_ARGUMENT ->
            "Data pesan tidak valid. Periksa kembali subjek dan isi pesan."
        else -> exception.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "Terjadi kesalahan saat memproses pesan."
    }
}

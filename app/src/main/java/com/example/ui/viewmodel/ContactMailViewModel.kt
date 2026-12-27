package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.CONTACT_MESSAGE_MAX
import com.example.data.remote.CONTACT_MESSAGE_MIN
import com.example.data.remote.CONTACT_SUBJECT_MAX
import com.example.data.remote.CONTACT_SUBJECT_MIN
import com.example.data.remote.ContactCategory
import com.example.data.remote.ContactMessage
import com.example.data.remote.OperationType
import com.example.data.remote.formatFirestoreErrorMessage
import com.example.data.remote.handleFirestoreError
import com.example.data.repository.ContactMailRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ContactMailListState {
    data object Loading : ContactMailListState
    data class Success(val messages: List<ContactMessage>) : ContactMailListState
    data class Error(val message: String) : ContactMailListState
}

data class ContactMailFormState(
    val category: ContactCategory = ContactCategory.PERTANYAAN,
    val subject: String = "",
    val message: String = "",
    val isSending: Boolean = false,
    val formError: String? = null,
    val deletingIds: Set<String> = emptySet(),
)

class ContactMailViewModel(
    private val userId: String,
    private val repository: ContactMailRepository,
) : ViewModel() {

    private val _formState = MutableStateFlow(ContactMailFormState())
    val formState: StateFlow<ContactMailFormState> = _formState.asStateFlow()

    val messagesState: StateFlow<ContactMailListState> = repository.observeMessages(userId)
        .map<List<ContactMessage>, ContactMailListState> { list ->
            ContactMailListState.Success(list)
        }
        .catch { cause ->
            if (cause is CancellationException) throw cause
            val ex = cause as? Exception ?: Exception(cause)
            handleFirestoreError(ex, OperationType.LIST, repository.messagesPath(userId))
            emit(ContactMailListState.Error(formatFirestoreErrorMessage(ex)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ContactMailListState.Loading,
        )

    fun setCategory(category: ContactCategory) {
        _formState.update { it.copy(category = category, formError = null) }
    }

    fun onSubjectChange(value: String) {
        _formState.update {
            it.copy(
                subject = value.take(CONTACT_SUBJECT_MAX),
                formError = null,
            )
        }
    }

    fun onMessageChange(value: String) {
        _formState.update {
            it.copy(
                message = value.take(CONTACT_MESSAGE_MAX),
                formError = null,
            )
        }
    }

    fun sendMessage(onSent: () -> Unit) {
        val snapshot = _formState.value
        if (snapshot.isSending) return
        val trimmedSubject = snapshot.subject.trim()
        val trimmedMessage = snapshot.message.trim()

        val validationError = when {
            trimmedSubject.length < CONTACT_SUBJECT_MIN ->
                "Subjek minimal $CONTACT_SUBJECT_MIN karakter."
            trimmedMessage.length < CONTACT_MESSAGE_MIN ->
                "Isi pesan minimal $CONTACT_MESSAGE_MIN karakter."
            else -> null
        }
        if (validationError != null) {
            _formState.update { it.copy(formError = validationError) }
            return
        }

        _formState.update { it.copy(isSending = true, formError = null) }
        viewModelScope.launch {
            val result = repository.sendMessage(
                subject = trimmedSubject,
                message = trimmedMessage,
                category = snapshot.category,
            )
            result.fold(
                onSuccess = {
                    _formState.update {
                        it.copy(
                            subject = "",
                            message = "",
                            isSending = false,
                            formError = null,
                        )
                    }
                    onSent()
                },
                onFailure = { error ->
                    val ex = error as? Exception ?: Exception(error)
                    _formState.update {
                        it.copy(
                            isSending = false,
                            formError = formatFirestoreErrorMessage(ex),
                        )
                    }
                },
            )
        }
    }

    fun deleteMessage(messageId: String, onFeedback: (String) -> Unit) {
        if (messageId.isBlank() || messageId in _formState.value.deletingIds) return
        _formState.update { it.copy(deletingIds = it.deletingIds + messageId) }
        viewModelScope.launch {
            val result = repository.deleteMessage(messageId)
            _formState.update { it.copy(deletingIds = it.deletingIds - messageId) }
            result.fold(
                onSuccess = { onFeedback("Pesan dihapus") },
                onFailure = { error ->
                    val ex = error as? Exception ?: Exception(error)
                    onFeedback(formatFirestoreErrorMessage(ex))
                },
            )
        }
    }
}

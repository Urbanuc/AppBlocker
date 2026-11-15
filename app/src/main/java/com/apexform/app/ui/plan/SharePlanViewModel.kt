package com.apexform.app.ui.plan

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.apexform.app.AppContainer
import com.apexform.app.container
import com.apexform.app.data.PlanCodec
import com.apexform.app.data.PlanSpec
import com.apexform.app.friends.Friend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ShareUi(
    val spec: PlanSpec? = null,
    val code: String = "",
    val message: String? = null,
    /** Friends to send to; empty unless Friends is switched on and set up. */
    val friends: List<Friend> = emptyList(),
    val sending: Boolean = false,
)

/** Export of one plan: share code, JSON file, or (only if asked) to one chosen friend. */
class SharePlanViewModel(savedState: SavedStateHandle, private val container: AppContainer) : ViewModel() {

    private val planId: Long = checkNotNull(savedState["planId"])
    private val state = MutableStateFlow(ShareUi())
    val ui: StateFlow<ShareUi> = state.asStateFlow()

    init {
        viewModelScope.launch {
            val spec = container.repo.planSpec(planId) ?: return@launch
            state.update { it.copy(spec = spec, code = PlanCodec.toShareCode(spec)) }
            // Friends are only looked up when the user turned the feature on.
            if (container.settings.state.value.friendsEnabled && container.friends.available) {
                val friends = runCatching { container.friends.friends() }.getOrDefault(emptyList())
                state.update { it.copy(friends = friends) }
            }
        }
    }

    fun saveToFile(context: Context, uri: Uri) {
        val spec = state.value.spec ?: return
        viewModelScope.launch {
            val ok = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(PlanCodec.toJson(spec, pretty = true).toByteArray()) }
                        ?: error("no stream")
                }
            }.isSuccess
            state.update { it.copy(message = if (ok) "Plan saved" else "Could not save the file") }
        }
    }

    /** Sends the plan to exactly this friend. They get an offer they can accept as a copy or decline. */
    fun sendTo(friend: Friend) {
        val current = state.value
        val spec = current.spec ?: return
        viewModelScope.launch {
            state.update { it.copy(sending = true) }
            val result = runCatching { container.friends.sharePlan(friend, spec.name, current.code) }
            state.update {
                it.copy(
                    sending = false,
                    message = if (result.isSuccess) "Sent to ${friend.username}" else (result.exceptionOrNull()?.message ?: "Could not send"),
                )
            }
        }
    }

    fun messageShown() = state.update { it.copy(message = null) }

    companion object {
        val Factory = viewModelFactory {
            initializer { SharePlanViewModel(createSavedStateHandle(), container) }
        }
    }
}

package com.apexform.app.ui.plan

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.apexform.app.AppContainer
import com.apexform.app.container
import com.apexform.app.data.PlanCodec
import com.apexform.app.data.PlanFormatException
import com.apexform.app.data.PlanSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ImportUi(
    val text: String = "",
    val error: String? = null,
    /** The validated plan waiting for the user's OK. Null while still entering a code. */
    val preview: PlanSpec? = null,
    val name: String = "",
    val makeActive: Boolean = false,
    /** Username of the friend who sent it, if it came through Friends. */
    val from: String? = null,
)

/** Import of a plan from a share code or file: validate, preview, rename, then create a copy. */
class ImportPlanViewModel(private val container: AppContainer) : ViewModel() {

    private val state = MutableStateFlow(ImportUi())
    val ui: StateFlow<ImportUi> = state.asStateFlow()

    private var shareId: String? = null

    init {
        // A plan a friend sent arrives here already as a code; it goes through the same checks.
        container.pendingImport?.let { pending ->
            container.pendingImport = null
            shareId = pending.shareId
            state.update { it.copy(from = pending.from) }
            preview(pending.code)
        }
    }

    fun setText(text: String) = state.update { it.copy(text = text.take(PlanCodec.MAX_INPUT_CHARS + 1), error = null) }

    fun setName(name: String) = state.update { it.copy(name = name.take(PlanCodec.MAX_NAME)) }

    fun setMakeActive(on: Boolean) = state.update { it.copy(makeActive = on) }

    /** Validates the text. Nothing is saved yet. */
    fun preview(text: String = state.value.text) {
        try {
            val spec = PlanCodec.parse(text)
            state.update { it.copy(preview = spec, name = spec.name, error = null) }
        } catch (e: PlanFormatException) {
            state.update { it.copy(preview = null, error = e.message) }
        }
    }

    fun previewFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            val text = try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        // Read a bounded amount only; a plan file is a few kilobytes.
                        val buffer = ByteArray(PlanCodec.MAX_INPUT_CHARS * 4 + 1)
                        var size = 0
                        while (size < buffer.size) {
                            val n = input.read(buffer, size, buffer.size - size)
                            if (n < 0) break
                            size += n
                        }
                        String(buffer, 0, size, Charsets.UTF_8)
                    }
                }
            } catch (e: Exception) {
                null
            }
            if (text == null) {
                state.update { it.copy(error = "That file could not be read.") }
            } else {
                preview(text)
            }
        }
    }

    fun backToInput() = state.update { it.copy(preview = null, error = null) }

    /** Saves the previewed plan as a new plan of its own. Existing plans and history are untouched. */
    fun import(onImported: (Long) -> Unit) {
        val current = state.value
        val spec = current.preview ?: return
        viewModelScope.launch {
            val id = container.repo.createPlan(spec.copy(name = current.name.ifBlank { spec.name }), active = current.makeActive)
            // An accepted offer from a friend is done with; remove it from the server.
            shareId?.let { share -> runCatching { container.friends.deletePlanShare(share) } }
            onImported(id)
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { ImportPlanViewModel(container) }
        }
    }
}

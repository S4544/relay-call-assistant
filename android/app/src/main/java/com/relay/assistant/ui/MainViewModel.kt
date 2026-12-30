package com.relay.assistant.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.relay.assistant.data.model.AssistantConfigDto
import com.relay.assistant.data.model.CallDto
import com.relay.assistant.data.model.InstructionDto
import com.relay.assistant.data.model.StatsDto
import com.relay.assistant.data.preferences.RelayPreferences
import com.relay.assistant.data.repository.RelayRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repo: RelayRepository,
    private val prefs: RelayPreferences
) : ViewModel() {

    val calls: StateFlow<List<CallDto>> = repo.calls
    val stats: StateFlow<StatsDto> = repo.stats
    val config: StateFlow<AssistantConfigDto?> = repo.config
    val instructions: StateFlow<List<InstructionDto>> = repo.instructions
    val liveCall: StateFlow<CallDto?> = repo.liveCall
    val liveIntentReason: StateFlow<String?> = repo.liveIntentReason
    val showIncomingCard: StateFlow<Boolean> = repo.showIncomingCard
    val guardians: StateFlow<List<com.relay.assistant.data.model.GuardianDto>> = repo.guardians
    val scamFeed: StateFlow<List<com.relay.assistant.data.model.ScamReportDto>> = repo.scamFeed
    val transactions: StateFlow<List<com.relay.assistant.data.model.TransactionDto>> = repo.transactions
    val monthlyBudget: StateFlow<Double> = repo.monthlyBudget
    val mandates: StateFlow<List<com.relay.assistant.data.model.MandateDto>> = repo.mandates
    val wsConnected: StateFlow<Boolean> = repo.wsConnected

    val serverUrl: StateFlow<String> = prefs.serverUrlFlow.stateIn(viewModelScope, SharingStarted.Eagerly, "")
    val userId: StateFlow<String> = prefs.userIdFlow.stateIn(viewModelScope, SharingStarted.Eagerly, "demo")
    val onboardingDone: StateFlow<Boolean> = prefs.onboardingDoneFlow.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _selectedCall = MutableStateFlow<CallDto?>(null)
    val selectedCall: StateFlow<CallDto?> = _selectedCall.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _healthStatus = MutableStateFlow<String?>(null)
    val healthStatus: StateFlow<String?> = _healthStatus.asStateFlow()

    private val _signedInEmail = MutableStateFlow(com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email)
    val signedInEmail: StateFlow<String?> = _signedInEmail.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages = _messages.asSharedFlow()

    init {
        repo.startRealtime()
        repo.syncFcmToken()
        refresh()
    }

    fun onSignedIn() {
        val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        _signedInEmail.value = user?.email ?: user?.uid
        repo.reconnectRealtime()
        repo.syncFcmToken()
        refresh()
    }

    fun signOut() {
        com.google.firebase.auth.FirebaseAuth.getInstance().signOut()
        _signedInEmail.value = null
        repo.reconnectRealtime()
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _busy.value = true
            repo.refreshAll().onFailure {
                _messages.tryEmit("Server unreachable: ${it.localizedMessage ?: "check Settings"}")
            }
            _busy.value = false
        }
    }

    fun loadCall(id: String) {
        viewModelScope.launch {
            repo.getCallDetail(id)
                .onSuccess { _selectedCall.value = it }
                .onFailure { _messages.tryEmit("Could not load call: ${it.localizedMessage}") }
        }
    }

    fun toggleScreenUnknown(enabled: Boolean) {
        val cur = config.value
        if (cur == null) {
            _messages.tryEmit("Connecting to server, please wait…")
            refresh()
            return
        }
        saveConfig(cur.copy(screenUnknown = enabled))
    }

    fun saveConfig(updated: AssistantConfigDto) {
        viewModelScope.launch {
            repo.updateConfig(updated)
                .onSuccess { _messages.tryEmit("Settings saved") }
                .onFailure { _messages.tryEmit("Save failed: ${it.localizedMessage}") }
        }
    }

    fun addInstruction(category: String, text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            repo.createInstruction(category.ifBlank { "Custom" }, text.trim())
                .onSuccess { _messages.tryEmit("Instruction added") }
                .onFailure { _messages.tryEmit("Failed: ${it.localizedMessage}") }
        }
    }

    fun toggleInstruction(ins: InstructionDto, enabled: Boolean) {
        viewModelScope.launch {
            repo.toggleInstruction(ins, enabled)
                .onFailure { _messages.tryEmit("Failed: ${it.localizedMessage}") }
        }
    }

    fun deleteInstruction(id: String) {
        viewModelScope.launch {
            repo.deleteInstruction(id)
                .onFailure { _messages.tryEmit("Failed: ${it.localizedMessage}") }
        }
    }

    fun simulateCall(scenario: String = "delivery", onStarted: (String) -> Unit = {}) {
        viewModelScope.launch {
            repo.simulateCall(scenario = scenario)
                .onSuccess { onStarted(it.id) }
                .onFailure { _messages.tryEmit("Demo call failed: ${it.localizedMessage}") }
        }
    }

    fun analyzeCall(
        fromNumber: String,
        callerLabel: String?,
        transcriptText: String,
        onDone: (String) -> Unit = {}
    ) {
        if (transcriptText.isBlank()) return
        viewModelScope.launch {
            repo.analyzeCall(fromNumber, callerLabel, transcriptText)
                .onSuccess {
                    _selectedCall.value = it
                    _messages.tryEmit("Call analyzed & summarized")
                    onDone(it.id)
                }
                .onFailure { _messages.tryEmit("Analysis failed: ${it.localizedMessage}") }
        }
    }

    fun setCallSpam(callId: String, spam: Boolean) {
        viewModelScope.launch {
            repo.setCallSpam(callId, spam)
                .onSuccess {
                    _selectedCall.value = it
                    _messages.tryEmit(if (spam) "Reported as spam" else "Marked as safe")
                }
                .onFailure { _messages.tryEmit("Update failed: ${it.localizedMessage}") }
        }
    }

    fun deleteCall(callId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repo.deleteCall(callId)
                .onSuccess {
                    _selectedCall.value = null
                    _messages.tryEmit("Call deleted")
                    onDeleted()
                }
                .onFailure { _messages.tryEmit("Delete failed: ${it.localizedMessage}") }
        }
    }

    fun replyToLiveCall(text: String) {
        val id = liveCall.value?.id ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            repo.replyToCall(id, text.trim())
                .onFailure { _messages.tryEmit("Reply failed: ${it.localizedMessage}") }
        }
    }

    fun joinLiveCall() {
        val id = liveCall.value?.id ?: return
        viewModelScope.launch {
            repo.joinCall(id)
                .onSuccess { _messages.tryEmit("Joined call (${it.mode})") }
                .onFailure { _messages.tryEmit("Join failed: ${it.localizedMessage}") }
        }
    }

    fun endLiveCall() {
        val id = liveCall.value?.id ?: return
        viewModelScope.launch {
            repo.endCall(id)
                .onFailure { _messages.tryEmit("End failed: ${it.localizedMessage}") }
        }
    }

    fun dismissIncomingCard() {
        repo.dismissIncomingCard()
    }

    fun updateConnectionSettings(newUrl: String, newUserId: String) {
        viewModelScope.launch {
            prefs.setServerUrl(newUrl)
            prefs.setUserId(newUserId)
            refresh()
            _messages.tryEmit("Connection settings updated")
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch { prefs.setOnboardingDone(true) }
    }

    fun resetOnboarding() {
        viewModelScope.launch { prefs.setOnboardingDone(false) }
    }

    fun checkServerHealth() {
        viewModelScope.launch {
            _healthStatus.value = "Checking..."
            repo.checkHealth()
                .onSuccess { _healthStatus.value = "Connected (${it.mode} mode)" }
                .onFailure { _healthStatus.value = "Unreachable: ${it.localizedMessage ?: "error"}" }
        }
    }

    fun addGuardian(name: String, phone: String, relation: String = "Family") {
        if (name.isBlank() || phone.isBlank()) return
        viewModelScope.launch {
            repo.addGuardian(name.trim(), phone.trim(), relation.trim().ifBlank { "Family" })
                .onSuccess { _messages.tryEmit("Guardian ${it.name} added") }
                .onFailure { _messages.tryEmit("Failed to add guardian: ${it.localizedMessage}") }
        }
    }

    fun deleteGuardian(id: String) {
        viewModelScope.launch {
            repo.deleteGuardian(id)
                .onSuccess { _messages.tryEmit("Guardian removed") }
                .onFailure { _messages.tryEmit("Failed to remove guardian: ${it.localizedMessage}") }
        }
    }

    fun reportScam(fromNumber: String, label: String) {
        if (fromNumber.isBlank() || label.isBlank()) return
        viewModelScope.launch {
            repo.reportScam(fromNumber.trim(), label.trim())
                .onSuccess { _messages.tryEmit("Reported ${it.number} to India Scam Feed") }
                .onFailure { _messages.tryEmit("Report failed: ${it.localizedMessage}") }
        }
    }

    fun addTransaction(
        amount: Double? = null,
        type: String? = null,
        merchant: String? = null,
        category: String? = null,
        sourceApp: String = "Manual",
        rawText: String = ""
    ) {
        viewModelScope.launch {
            repo.addTransaction(amount, type, merchant, category, sourceApp, rawText)
                .onSuccess { _messages.tryEmit("Saved ₹${it.amount.toInt()} • ${it.merchant}") }
                .onFailure { _messages.tryEmit("Could not save expense: ${it.localizedMessage}") }
        }
    }

    fun deleteTransaction(id: String) {
        viewModelScope.launch {
            repo.deleteTransaction(id)
                .onSuccess { _messages.tryEmit("Transaction deleted") }
                .onFailure { _messages.tryEmit("Delete failed: ${it.localizedMessage}") }
        }
    }

    fun updateBudget(amount: Double) {
        if (amount <= 0) return
        viewModelScope.launch {
            repo.updateBudget(amount)
                .onSuccess { _messages.tryEmit("Monthly budget set to ₹${it.toInt()}") }
                .onFailure { _messages.tryEmit("Budget update failed: ${it.localizedMessage}") }
        }
    }

    fun syncBankSms(context: android.content.Context) {
        viewModelScope.launch {
            _busy.value = true
            repo.syncBankSmsFromInbox(context)
                .onSuccess { count ->
                    if (count > 0) _messages.tryEmit("Imported $count UPI/Bank transactions from SMS")
                    else _messages.tryEmit("No new UPI/Bank SMS found in last 7 days")
                }
                .onFailure { _messages.tryEmit("SMS sync failed: ${it.localizedMessage}") }
            _busy.value = false
        }
    }

    fun addMandate(serviceName: String, amount: Double, appName: String, cycle: String = "Monthly") {
        if (serviceName.isBlank() || amount <= 0) return
        viewModelScope.launch {
            repo.addMandate(serviceName.trim(), amount, appName.trim().ifBlank { "UPI" }, cycle)
                .onSuccess { _messages.tryEmit("AutoPay added: ${it.serviceName} (${it.appName})") }
                .onFailure { _messages.tryEmit("Failed to add AutoPay: ${it.localizedMessage}") }
        }
    }

    fun toggleMandateStatus(id: String, active: Boolean) {
        viewModelScope.launch {
            repo.toggleMandateStatus(id, active)
                .onFailure { _messages.tryEmit("Update failed: ${it.localizedMessage}") }
        }
    }

    fun deleteMandate(id: String) {
        viewModelScope.launch {
            repo.deleteMandate(id)
                .onSuccess { _messages.tryEmit("AutoPay removed") }
                .onFailure { _messages.tryEmit("Delete failed: ${it.localizedMessage}") }
        }
    }
}

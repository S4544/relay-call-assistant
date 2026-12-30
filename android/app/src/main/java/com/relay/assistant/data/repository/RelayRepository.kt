package com.relay.assistant.data.repository

import com.relay.assistant.data.model.AssistantConfigDto
import com.relay.assistant.data.model.CallDto
import com.relay.assistant.data.model.CallStatus
import com.relay.assistant.data.model.CreateInstructionRequest
import com.relay.assistant.data.model.HealthResponse
import com.relay.assistant.data.model.InstructionDto
import com.relay.assistant.data.model.ReplyRequest
import com.relay.assistant.data.model.ScreeningEventRequest
import com.relay.assistant.data.model.ScreeningEventResponse
import com.relay.assistant.data.model.SimulateCallRequest
import com.relay.assistant.data.model.StatsDto
import com.relay.assistant.data.model.UpdateInstructionRequest
import com.relay.assistant.data.model.WsEvent
import com.relay.assistant.data.preferences.RelayPreferences
import com.relay.assistant.data.remote.RelayApi
import com.relay.assistant.data.remote.RelayWebSocketClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RelayRepository @Inject constructor(
    private val api: RelayApi,
    private val ws: RelayWebSocketClient,
    private val prefs: RelayPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _calls = MutableStateFlow<List<CallDto>>(emptyList())
    val calls: StateFlow<List<CallDto>> = _calls.asStateFlow()

    private val _stats = MutableStateFlow(StatsDto())
    val stats: StateFlow<StatsDto> = _stats.asStateFlow()

    private val _config = MutableStateFlow<AssistantConfigDto?>(null)
    val config: StateFlow<AssistantConfigDto?> = _config.asStateFlow()

    private val _instructions = MutableStateFlow<List<InstructionDto>>(emptyList())
    val instructions: StateFlow<List<InstructionDto>> = _instructions.asStateFlow()

    private val _liveCall = MutableStateFlow<CallDto?>(null)
    val liveCall: StateFlow<CallDto?> = _liveCall.asStateFlow()

    private val _liveIntentReason = MutableStateFlow<String?>(null)
    val liveIntentReason: StateFlow<String?> = _liveIntentReason.asStateFlow()

    private val _showIncomingCard = MutableStateFlow(false)
    val showIncomingCard: StateFlow<Boolean> = _showIncomingCard.asStateFlow()

    private val _guardians = MutableStateFlow<List<com.relay.assistant.data.model.GuardianDto>>(emptyList())
    val guardians: StateFlow<List<com.relay.assistant.data.model.GuardianDto>> = _guardians.asStateFlow()

    private val _scamFeed = MutableStateFlow<List<com.relay.assistant.data.model.ScamReportDto>>(emptyList())
    val scamFeed: StateFlow<List<com.relay.assistant.data.model.ScamReportDto>> = _scamFeed.asStateFlow()

    private val _transactions = MutableStateFlow<List<com.relay.assistant.data.model.TransactionDto>>(emptyList())
    val transactions: StateFlow<List<com.relay.assistant.data.model.TransactionDto>> = _transactions.asStateFlow()

    private val _monthlyBudget = MutableStateFlow(15000.0)
    val monthlyBudget: StateFlow<Double> = _monthlyBudget.asStateFlow()

    private val _mandates = MutableStateFlow<List<com.relay.assistant.data.model.MandateDto>>(emptyList())
    val mandates: StateFlow<List<com.relay.assistant.data.model.MandateDto>> = _mandates.asStateFlow()

    val wsConnected: StateFlow<Boolean> = ws.connected

    init {
        scope.launch {
            ws.events.collect { handleWsEvent(it) }
        }
    }

    fun startRealtime() {
        scope.launch {
            combine(prefs.serverUrlFlow, prefs.userIdFlow) { url, uid -> url to uid }
                .collect { (url, uid) ->
                    val token = runCatching {
                        com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                            ?.let { com.google.android.gms.tasks.Tasks.await(it.getIdToken(false)).token }
                    }.getOrNull()
                    ws.connect(url, uid, token)
                }
        }
    }

    fun reconnectRealtime() {
        scope.launch {
            val url = prefs.getServerUrl()
            val uid = prefs.getUserId()
            val token = runCatching {
                com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                    ?.let { com.google.android.gms.tasks.Tasks.await(it.getIdToken(false)).token }
            }.getOrNull()
            ws.disconnect()
            ws.connect(url, uid, token)
        }
    }

    suspend fun registerFcmToken(token: String) {
        runCatching { api.registerFcmToken(com.relay.assistant.data.model.FcmTokenRequest(token)) }
    }

    fun syncFcmToken() {
        com.google.firebase.messaging.FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            if (!token.isNullOrBlank()) {
                scope.launch { registerFcmToken(token) }
            }
        }
    }

    fun stopRealtime() {
        ws.disconnect()
    }

    fun dismissIncomingCard() {
        _showIncomingCard.value = false
    }

    internal fun handleWsEvent(ev: WsEvent) {
        when (ev) {
            is WsEvent.CallStarted -> {
                _liveCall.value = ev.call
                _liveIntentReason.value = null
                _showIncomingCard.value = true
                upsertCallInList(ev.call)
            }
            is WsEvent.Transcript -> {
                val cur = _liveCall.value
                if (cur != null && cur.id == ev.callId) {
                    val updated = cur.copy(transcript = cur.transcript + ev.turn)
                    _liveCall.value = updated
                    upsertCallInList(updated)
                }
            }
            is WsEvent.IntentDetected -> {
                val cur = _liveCall.value
                if (cur != null && cur.id == ev.callId) {
                    _liveIntentReason.value = ev.reason
                    val updated = cur.copy(intent = ev.intent, spam = ev.intent.name == "SPAM")
                    _liveCall.value = updated
                    upsertCallInList(updated)
                }
            }
            is WsEvent.CallUpdated -> {
                val cur = _liveCall.value
                if (cur != null && cur.id == ev.call.id) {
                    // Preserve streamed transcript if server sent a lighter patch
                    val merged = if (ev.call.transcript.isEmpty()) ev.call.copy(transcript = cur.transcript) else ev.call
                    _liveCall.value = merged
                }
                upsertCallInList(ev.call)
            }
            is WsEvent.CallEnded -> {
                _liveCall.value = ev.call
                _showIncomingCard.value = false
                upsertCallInList(ev.call)
                scope.launch { refreshStats() }
            }
        }
    }

    private fun upsertCallInList(call: CallDto) {
        val current = _calls.value.toMutableList()
        val idx = current.indexOfFirst { it.id == call.id }
        if (idx >= 0) current[idx] = call else current.add(0, call)
        _calls.value = current
    }

    suspend fun refreshAll(): Result<Unit> = runCatching {
        val cfg = api.getConfig()
        _config.value = cfg
        prefs.setScreenUnknownCache(cfg.screenUnknown)
        _stats.value = api.getStats()
        _calls.value = api.listCalls()
        _instructions.value = api.listInstructions()
        runCatching { _guardians.value = api.listGuardians() }
        runCatching { _scamFeed.value = api.getScamFeed() }
        runCatching { _transactions.value = api.listTransactions() }
        runCatching { _monthlyBudget.value = api.getBudget().monthlyBudget }
        runCatching { _mandates.value = api.listMandates() }
    }

    suspend fun refreshStats(): Result<StatsDto> = runCatching {
        api.getStats().also { _stats.value = it }
    }

    suspend fun getCallDetail(id: String): Result<CallDto> = runCatching {
        api.getCall(id).also { call ->
            upsertCallInList(call)
            if (_liveCall.value?.id == id || (call.status != CallStatus.ENDED && _liveCall.value == null)) {
                _liveCall.value = call
            }
        }
    }

    suspend fun updateConfig(cfg: AssistantConfigDto): Result<AssistantConfigDto> = runCatching {
        api.updateConfig(cfg).also {
            _config.value = it
            prefs.setScreenUnknownCache(it.screenUnknown)
        }
    }

    suspend fun createInstruction(category: String, text: String): Result<InstructionDto> = runCatching {
        api.createInstruction(CreateInstructionRequest(category, text, true)).also { created ->
            _instructions.value = _instructions.value + created
        }
    }

    suspend fun toggleInstruction(ins: InstructionDto, enabled: Boolean): Result<InstructionDto> = runCatching {
        api.updateInstruction(ins.id, UpdateInstructionRequest(enabled = enabled)).also { updated ->
            _instructions.value = _instructions.value.map { if (it.id == updated.id) updated else it }
        }
    }

    suspend fun deleteInstruction(id: String): Result<Unit> = runCatching {
        api.deleteInstruction(id)
        _instructions.value = _instructions.value.filterNot { it.id == id }
    }

    suspend fun simulateCall(scenario: String = "delivery", fromNumber: String? = null): Result<CallDto> = runCatching {
        api.simulateCall(SimulateCallRequest(fromNumber = fromNumber, scenario = scenario)).also { call ->
            _liveCall.value = call
            _showIncomingCard.value = true
            upsertCallInList(call)
        }
    }

    suspend fun analyzeCall(fromNumber: String, callerLabel: String?, transcriptText: String): Result<CallDto> = runCatching {
        api.analyzeCall(
            com.relay.assistant.data.model.AnalyzeCallRequest(
                fromNumber = fromNumber.ifBlank { "Unknown" },
                callerLabel = callerLabel?.takeIf { it.isNotBlank() },
                transcriptText = transcriptText
            )
        ).also { call ->
            upsertCallInList(call)
            refreshStats()
        }
    }

    suspend fun setCallSpam(callId: String, spam: Boolean): Result<CallDto> = runCatching {
        api.updateCall(callId, com.relay.assistant.data.model.UpdateCallRequest(spam = spam)).also { updated ->
            upsertCallInList(updated)
            refreshStats()
        }
    }

    suspend fun deleteCall(callId: String): Result<Unit> = runCatching {
        api.deleteCall(callId)
        _calls.value = _calls.value.filterNot { it.id == callId }
        if (_liveCall.value?.id == callId) _liveCall.value = null
        refreshStats()
    }

    suspend fun replyToCall(callId: String, text: String): Result<Unit> = runCatching {
        api.replyToCall(callId, ReplyRequest(text))
    }

    suspend fun joinCall(callId: String) = runCatching {
        api.joinCall(callId)
    }

    suspend fun endCall(callId: String): Result<Unit> = runCatching {
        api.endCall(callId)
        _showIncomingCard.value = false
    }

    suspend fun reportScreeningEvent(fromNumber: String): Result<ScreeningEventResponse> = runCatching {
        api.screeningEvent(ScreeningEventRequest(fromNumber))
    }

    suspend fun checkHealth(): Result<HealthResponse> = runCatching { api.health() }

    suspend fun addGuardian(name: String, phone: String, relation: String): Result<com.relay.assistant.data.model.GuardianDto> = runCatching {
        api.createGuardian(com.relay.assistant.data.model.CreateGuardianRequest(name, phone, relation)).also { created ->
            _guardians.value = _guardians.value + created
        }
    }

    suspend fun deleteGuardian(id: String): Result<Unit> = runCatching {
        api.deleteGuardian(id)
        _guardians.value = _guardians.value.filterNot { it.id == id }
    }

    suspend fun reportScam(fromNumber: String, label: String): Result<com.relay.assistant.data.model.ScamReportDto> = runCatching {
        api.reportScam(com.relay.assistant.data.model.ReportScamRequest(fromNumber, label)).also { report ->
            val current = _scamFeed.value.toMutableList()
            val idx = current.indexOfFirst { it.number == report.number }
            if (idx >= 0) current[idx] = report else current.add(0, report)
            _scamFeed.value = current
        }
    }

    suspend fun addTransaction(
        amount: Double? = null,
        type: String? = null,
        merchant: String? = null,
        category: String? = null,
        sourceApp: String = "Manual",
        rawText: String = ""
    ): Result<com.relay.assistant.data.model.TransactionDto> = runCatching {
        api.createTransaction(
            com.relay.assistant.data.model.CreateTransactionRequest(
                amount = amount,
                type = type,
                merchant = merchant,
                category = category,
                sourceApp = sourceApp,
                rawText = rawText
            )
        ).also { created ->
            _transactions.value = listOf(created) + _transactions.value
        }
    }

    suspend fun deleteTransaction(id: String): Result<Unit> = runCatching {
        api.deleteTransaction(id)
        _transactions.value = _transactions.value.filterNot { it.id == id }
    }

    suspend fun updateBudget(amount: Double): Result<Double> = runCatching {
        api.updateBudget(com.relay.assistant.data.model.BudgetDto(amount)).monthlyBudget.also {
            _monthlyBudget.value = it
        }
    }

    suspend fun syncBankSmsFromInbox(context: android.content.Context): Result<Int> = runCatching {
        val cutoffMs = System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L
        val txCutoffMs = System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L
        val existingRaw = _transactions.value.map { it.rawText }.toHashSet()
        val existingMandates = _mandates.value.map { "${it.serviceName.lowercase()}|${it.appName.lowercase()}|${it.amount.toInt()}" }.toHashSet()
        var imported = 0
        val cursor = context.contentResolver.query(
            android.provider.Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(
                android.provider.Telephony.Sms.ADDRESS,
                android.provider.Telephony.Sms.BODY,
                android.provider.Telephony.Sms.DATE
            ),
            "${android.provider.Telephony.Sms.DATE} >= ?",
            arrayOf(cutoffMs.toString()),
            "${android.provider.Telephony.Sms.DATE} DESC"
        )
        cursor?.use { c ->
            val idxAddr = c.getColumnIndex(android.provider.Telephony.Sms.ADDRESS)
            val idxBody = c.getColumnIndex(android.provider.Telephony.Sms.BODY)
            val idxDate = c.getColumnIndex(android.provider.Telephony.Sms.DATE)
            var checked = 0
            while (c.moveToNext() && checked < 150 && imported < 35) {
                checked++
                val addr = if (idxAddr >= 0) c.getString(idxAddr).orEmpty() else ""
                val body = if (idxBody >= 0) c.getString(idxBody).orEmpty() else ""
                val dateMs = if (idxDate >= 0) c.getLong(idxDate) else 0L
                if (body.isBlank()) continue

                val parsedMandate = com.relay.assistant.util.UpiParser.parseMandate(body, addr, "SMS")
                if (parsedMandate != null) {
                    val mKey = "${parsedMandate.serviceName.lowercase()}|${parsedMandate.appName.lowercase()}|${parsedMandate.amount.toInt()}"
                    if (mKey !in existingMandates) {
                        addMandate(
                            serviceName = parsedMandate.serviceName,
                            amount = parsedMandate.amount,
                            appName = parsedMandate.appName,
                            cycle = parsedMandate.cycle,
                            rawText = body
                        ).onSuccess {
                            existingMandates.add(mKey)
                            imported++
                        }
                    }
                }

                if (dateMs >= txCutoffMs && body !in existingRaw) {
                    val parsed = com.relay.assistant.util.UpiParser.parse(body, addr, "SMS") ?: continue
                    addTransaction(
                        amount = parsed.amount,
                        type = parsed.type,
                        merchant = parsed.merchant,
                        category = parsed.category,
                        sourceApp = "SMS",
                        rawText = body
                    ).onSuccess {
                        existingRaw.add(body)
                        imported++
                    }
                }
            }
        }
        imported
    }

    suspend fun addMandate(
        serviceName: String,
        amount: Double,
        appName: String,
        cycle: String = "Monthly",
        nextDueAt: String = cycle,
        rawText: String = ""
    ): Result<com.relay.assistant.data.model.MandateDto> = runCatching {
        api.createMandate(
            com.relay.assistant.data.model.CreateMandateRequest(
                serviceName = serviceName,
                amount = amount,
                appName = appName,
                cycle = cycle,
                status = "Active",
                nextDueAt = nextDueAt,
                rawText = rawText
            )
        ).also { created ->
            _mandates.value = listOf(created) + _mandates.value
        }
    }

    suspend fun toggleMandateStatus(id: String, active: Boolean): Result<com.relay.assistant.data.model.MandateDto> = runCatching {
        val status = if (active) "Active" else "Paused"
        api.updateMandateStatus(id, com.relay.assistant.data.model.UpdateMandateRequest(status)).also { updated ->
            _mandates.value = _mandates.value.map { if (it.id == updated.id) updated else it }
        }
    }

    suspend fun deleteMandate(id: String): Result<Unit> = runCatching {
        api.deleteMandate(id)
        _mandates.value = _mandates.value.filterNot { it.id == id }
    }
}

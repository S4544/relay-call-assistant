package com.relay.assistant.data.remote

import com.relay.assistant.data.model.AssistantConfigDto
import com.relay.assistant.data.model.CallDto
import com.relay.assistant.data.model.CreateInstructionRequest
import com.relay.assistant.data.model.HealthResponse
import com.relay.assistant.data.model.InstructionDto
import com.relay.assistant.data.model.JoinResponse
import com.relay.assistant.data.model.ReplyRequest
import com.relay.assistant.data.model.ScreeningEventRequest
import com.relay.assistant.data.model.ScreeningEventResponse
import com.relay.assistant.data.model.SimulateCallRequest
import com.relay.assistant.data.model.StatsDto
import com.relay.assistant.data.model.UpdateInstructionRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface RelayApi {
    @GET("health")
    suspend fun health(): HealthResponse

    @GET("api/stats")
    suspend fun getStats(): StatsDto

    @GET("api/calls")
    suspend fun listCalls(): List<CallDto>

    @GET("api/calls/{id}")
    suspend fun getCall(@Path("id") id: String): CallDto

    @PUT("api/calls/{id}")
    suspend fun updateCall(
        @Path("id") id: String,
        @Body body: com.relay.assistant.data.model.UpdateCallRequest
    ): CallDto

    @DELETE("api/calls/{id}")
    suspend fun deleteCall(@Path("id") id: String): Response<Unit>

    @POST("api/calls/{id}/reply")
    suspend fun replyToCall(@Path("id") id: String, @Body body: ReplyRequest): Response<Unit>

    @POST("api/calls/{id}/join")
    suspend fun joinCall(@Path("id") id: String): JoinResponse

    @POST("api/calls/{id}/end")
    suspend fun endCall(@Path("id") id: String): Response<Unit>

    @GET("api/config")
    suspend fun getConfig(): AssistantConfigDto

    @PUT("api/config")
    suspend fun updateConfig(@Body config: AssistantConfigDto): AssistantConfigDto

    @GET("api/instructions")
    suspend fun listInstructions(): List<InstructionDto>

    @POST("api/instructions")
    suspend fun createInstruction(@Body body: CreateInstructionRequest): InstructionDto

    @PUT("api/instructions/{id}")
    suspend fun updateInstruction(
        @Path("id") id: String,
        @Body body: UpdateInstructionRequest
    ): InstructionDto

    @DELETE("api/instructions/{id}")
    suspend fun deleteInstruction(@Path("id") id: String): Response<Unit>

    @POST("api/simulate-call")
    suspend fun simulateCall(@Body body: SimulateCallRequest): CallDto

    @POST("api/analyze-call")
    suspend fun analyzeCall(@Body body: com.relay.assistant.data.model.AnalyzeCallRequest): CallDto

    @POST("api/screening-event")
    suspend fun screeningEvent(@Body body: ScreeningEventRequest): ScreeningEventResponse

    @POST("api/devices/fcm-token")
    suspend fun registerFcmToken(@Body body: com.relay.assistant.data.model.FcmTokenRequest): Response<Unit>

    @GET("api/guardians")
    suspend fun listGuardians(): List<com.relay.assistant.data.model.GuardianDto>

    @POST("api/guardians")
    suspend fun createGuardian(@Body body: com.relay.assistant.data.model.CreateGuardianRequest): com.relay.assistant.data.model.GuardianDto

    @DELETE("api/guardians/{id}")
    suspend fun deleteGuardian(@Path("id") id: String): Response<Unit>

    @GET("api/scam-feed")
    suspend fun getScamFeed(): List<com.relay.assistant.data.model.ScamReportDto>

    @POST("api/scam-report")
    suspend fun reportScam(@Body body: com.relay.assistant.data.model.ReportScamRequest): com.relay.assistant.data.model.ScamReportDto

    @GET("api/transactions")
    suspend fun listTransactions(): List<com.relay.assistant.data.model.TransactionDto>

    @POST("api/transactions")
    suspend fun createTransaction(@Body body: com.relay.assistant.data.model.CreateTransactionRequest): com.relay.assistant.data.model.TransactionDto

    @DELETE("api/transactions/{id}")
    suspend fun deleteTransaction(@Path("id") id: String): Response<Unit>

    @GET("api/budget")
    suspend fun getBudget(): com.relay.assistant.data.model.BudgetDto

    @PUT("api/budget")
    suspend fun updateBudget(@Body body: com.relay.assistant.data.model.BudgetDto): com.relay.assistant.data.model.BudgetDto

    @GET("api/mandates")
    suspend fun listMandates(): List<com.relay.assistant.data.model.MandateDto>

    @POST("api/mandates")
    suspend fun createMandate(@Body body: com.relay.assistant.data.model.CreateMandateRequest): com.relay.assistant.data.model.MandateDto

    @PUT("api/mandates/{id}")
    suspend fun updateMandateStatus(
        @Path("id") id: String,
        @Body body: com.relay.assistant.data.model.UpdateMandateRequest
    ): com.relay.assistant.data.model.MandateDto

    @DELETE("api/mandates/{id}")
    suspend fun deleteMandate(@Path("id") id: String): Response<Unit>
}

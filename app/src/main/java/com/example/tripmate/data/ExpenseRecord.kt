package com.example.tripmate.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ExpenseRecord(
    val id: String,

    @SerialName("trip_id")
    val tripId: String,

    @SerialName("user_id")
    val userId: String,

    @SerialName("expense_name")
    val expenseName: String,

    val amount: Double,

    val category: String,

    @SerialName("expense_date")
    val expenseDate: String,

    val notes: String? = null,

    @SerialName("created_at")
    val createdAt: String
)

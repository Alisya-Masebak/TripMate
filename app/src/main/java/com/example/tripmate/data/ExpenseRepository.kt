package com.example.tripmate.data

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class NewExpenseRecord(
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

    val notes: String?
)

class ExpenseRepository {

    private val supabase = SupabaseClient.client
    private val tripRepository = TripRepository()

    private val allowedCategories = setOf(
        "Food & Drinks",
        "Transport",
        "Stay & Activities",
        "Other"
    )

    private suspend fun getCurrentUserId(): String {
        supabase.auth.awaitInitialization()

        return supabase.auth.currentUserOrNull()?.id
            ?: throw IllegalStateException(
                "Please sign in before accessing expenses."
            )
    }

    suspend fun getExpensesForTrip(tripId: String): List<ExpenseRecord> {
        require(tripId.isNotBlank()) {
            "Trip ID is required to load expenses."
        }

        val userId = getCurrentUserId()

        return supabase
            .from("expenses")
            .select(
                columns = Columns.raw(
                    """
                    id,
                    trip_id,
                    user_id,
                    expense_name,
                    amount,
                    category,
                    expense_date,
                    notes,
                    created_at
                    """.trimIndent()
                )
            ) {
                filter {
                    eq("trip_id", tripId)
                    eq("user_id", userId)
                }

                order(
                    column = "expense_date",
                    order = Order.DESCENDING
                )
            }
            .decodeList<ExpenseRecord>()
    }

    suspend fun addExpense(
        tripId: String,
        expenseName: String,
        amount: Double,
        category: String,
        expenseDate: String,
        notes: String?
    ) {
        require(tripId.isNotBlank()) {
            "Trip ID is required."
        }
        require(expenseName.isNotBlank()) {
            "Expense name is required."
        }
        require(amount.isFinite() && amount > 0.0) {
            "Enter a valid expense amount."
        }
        require(category in allowedCategories) {
            "Choose a valid expense category."
        }
        require(expenseDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
            "Choose a valid expense date."
        }

        val userId = getCurrentUserId()

        // Confirm that the selected trip belongs to the signed-in user.
        tripRepository.getTripById(tripId)

        val record = NewExpenseRecord(
            tripId = tripId,
            userId = userId,
            expenseName = expenseName.trim(),
            amount = amount,
            category = category,
            expenseDate = expenseDate,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() }
        )

        supabase
            .from("expenses")
            .insert(record)
    }
}

package com.example.tripmate.data

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TripRecord(
    val id: String,

    @SerialName("user_id")
    val userId: String,

    @SerialName("trip_name")
    val tripName: String,

    val destination: String,

    @SerialName("start_date")
    val startDate: String,

    @SerialName("end_date")
    val endDate: String,

    val budget: Double
)

@Serializable
private data class NewTripRecord(
    @SerialName("user_id")
    val userId: String,

    @SerialName("trip_name")
    val tripName: String,

    val destination: String,

    @SerialName("start_date")
    val startDate: String,

    @SerialName("end_date")
    val endDate: String,

    val budget: Double
)

class TripRepository {

    private val supabase = SupabaseClient.client

    // Get the currently authenticated user's ID.
    private suspend fun getCurrentUserId(): String {
        supabase.auth.awaitInitialization()

        return supabase.auth.currentUserOrNull()?.id
            ?: throw IllegalStateException(
                "Please sign in before accessing your trips."
            )
    }

    // CREATE TRIP
    suspend fun createTrip(
        tripName: String,
        destination: String,
        startDate: String,
        endDate: String,
        budget: Double
    ): TripRecord {

        val userId = getCurrentUserId()

        val newTrip = NewTripRecord(
            userId = userId,
            tripName = tripName.trim(),
            destination = destination.trim(),
            startDate = startDate,
            endDate = endDate,
            budget = budget
        )

        return supabase
            .from("trips")
            .insert(newTrip) {
                select()
            }
            .decodeSingle<TripRecord>()
    }

    // GET ALL TRIPS BELONGING TO THE SIGNED-IN USER
    suspend fun getMyTrips(): List<TripRecord> {

        val userId = getCurrentUserId()

        return supabase
            .from("trips")
            .select {
                filter {
                    eq("user_id", userId)
                }

                order(
                    column = "start_date",
                    order = Order.ASCENDING
                )
            }
            .decodeList<TripRecord>()
    }

    // GET ONE TRIP
    suspend fun getTripById(
        tripId: String
    ): TripRecord {

        val userId = getCurrentUserId()

        require(tripId.isNotBlank()) {
            "Trip ID is required."
        }

        return supabase
            .from("trips")
            .select {
                filter {
                    eq("id", tripId)
                    eq("user_id", userId)
                }
            }
            .decodeSingle<TripRecord>()
    }

    // UPDATE TRIP
    suspend fun updateTrip(
        tripId: String,
        tripName: String,
        destination: String,
        startDate: String,
        endDate: String,
        budget: Double
    ) {

        val userId = getCurrentUserId()

        require(tripId.isNotBlank()) {
            "Trip ID is required."
        }

        supabase
            .from("trips")
            .update({

                set("trip_name", tripName.trim())
                set("destination", destination.trim())
                set("start_date", startDate)
                set("end_date", endDate)
                set("budget", budget)

            }) {
                filter {
                    eq("id", tripId)
                    eq("user_id", userId)
                }
            }
    }

    // DELETE TRIP
    suspend fun deleteTrip(
        tripId: String
    ) {

        val userId = getCurrentUserId()

        require(tripId.isNotBlank()) {
            "Trip ID is required."
        }

        supabase
            .from("trips")
            .delete {
                filter {
                    eq("id", tripId)
                    eq("user_id", userId)
                }
            }
    }
}

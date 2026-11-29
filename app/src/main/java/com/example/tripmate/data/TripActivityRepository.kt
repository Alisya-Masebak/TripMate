package com.example.tripmate.data

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class NewTripActivityRecord(
    @SerialName("trip_id")
    val tripId: String,

    @SerialName("user_id")
    val userId: String,

    @SerialName("day_number")
    val dayNumber: Int,

    @SerialName("destination_id")
    val destinationId: String,

    val location: String,

    @SerialName("activity_name")
    val activityName: String,

    val description: String?,

    @SerialName("image_url")
    val imageUrl: String?
)

@Serializable
private data class ExistingTripActivityRecord(
    val id: String
)

class TripActivityRepository {

    private val supabase = SupabaseClient.client
    private val tripRepository = TripRepository()

    suspend fun addDestinationToTrip(
        tripId: String,
        dayNumber: Int,
        destinationId: String,
        destinationName: String,
        country: String,
        description: String?,
        imageUrl: String?
    ) {
        require(tripId.isNotBlank()) { "Trip ID is required." }
        require(destinationId.isNotBlank()) { "Destination ID is required." }
        require(dayNumber > 0) { "Choose a valid itinerary day." }

        supabase.auth.awaitInitialization()
        val userId = supabase.auth.currentUserOrNull()?.id
            ?: throw IllegalStateException(
                "Please sign in before adding itinerary activities."
            )

        // Confirm that the selected trip belongs to the current user.
        val trip = tripRepository.getTripById(tripId)
        val tripDays = java.time.temporal.ChronoUnit.DAYS.between(
            java.time.LocalDate.parse(trip.startDate),
            java.time.LocalDate.parse(trip.endDate)
        ).toInt() + 1

        require(dayNumber <= tripDays) {
            "The selected day is outside this trip's date range."
        }

        // Give the user a clear message before attempting the insert.
        // The database unique index remains the final protection against
        // two simultaneous requests creating the same itinerary entry.
        val existingEntries = supabase
            .from("trip_activities")
            .select(columns = Columns.raw("id")) {
                filter {
                    eq("trip_id", tripId)
                    eq("user_id", userId)
                    eq("day_number", dayNumber)
                    eq("destination_id", destinationId)
                }
            }
            .decodeList<ExistingTripActivityRecord>()

        if (existingEntries.isNotEmpty()) {
            throw IllegalStateException(
                "This destination has already been added to this trip for the selected day. You can add it on a different day."
            )
        }

        val record = NewTripActivityRecord(
            tripId = tripId,
            userId = userId,
            dayNumber = dayNumber,
            destinationId = destinationId,
            location = "$destinationName, $country",
            activityName = "Visit $destinationName",
            description = description,
            imageUrl = imageUrl
        )

        supabase
            .from("trip_activities")
            .insert(record)
    }
}

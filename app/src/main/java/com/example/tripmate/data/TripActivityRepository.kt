package com.example.tripmate.data

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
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

        // Ensures the selected trip is owned by the current user.
        val trip = tripRepository.getTripById(tripId)
        val tripDays = java.time.temporal.ChronoUnit.DAYS.between(
            java.time.LocalDate.parse(trip.startDate),
            java.time.LocalDate.parse(trip.endDate)
        ).toInt() + 1

        require(dayNumber <= tripDays) {
            "The selected day is outside this trip's date range."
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

package com.example.tripmate.data

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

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
private data class NewCustomTripActivityRecord(
    @SerialName("trip_id")
    val tripId: String,

    @SerialName("user_id")
    val userId: String,

    @SerialName("day_number")
    val dayNumber: Int,

    @SerialName("destination_id")
    val destinationId: String? = null,

    val location: String,

    @SerialName("activity_name")
    val activityName: String,

    @SerialName("activity_time")
    val activityTime: String? = null,

    val description: String? = null,

    val transportation: String? = null,

    @SerialName("travel_notes")
    val travelNotes: String? = null
)

@Serializable
private data class ExistingTripActivityRecord(
    val id: String
)

@Serializable
data class TripActivityRecord(
    val id: String,

    @SerialName("trip_id")
    val tripId: String,

    @SerialName("user_id")
    val userId: String,

    @SerialName("day_number")
    val dayNumber: Int,

    @SerialName("destination_id")
    val destinationId: String? = null,

    val location: String,

    @SerialName("activity_name")
    val activityName: String,

    @SerialName("activity_time")
    val activityTime: String? = null,

    val description: String? = null,

    val transportation: String? = null,

    @SerialName("travel_notes")
    val travelNotes: String? = null,

    @SerialName("image_url")
    val imageUrl: String? = null,

    @SerialName("created_at")
    val createdAt: String,

    @SerialName("updated_at")
    val updatedAt: String
)

class TripActivityRepository {

    private val supabase = SupabaseClient.client
    private val tripRepository = TripRepository()

    private suspend fun getCurrentUserId(): String {
        supabase.auth.awaitInitialization()
        return supabase.auth.currentUserOrNull()?.id
            ?: throw IllegalStateException(
                "Please sign in before accessing itinerary activities."
            )
    }

    /**
     * Returns only activities belonging to the requested trip and signed-in user.
     * The trip lookup also verifies that the user owns the parent trip.
     */
    suspend fun getTripActivities(tripId: String): List<TripActivityRecord> {
        require(tripId.isNotBlank()) { "Trip ID is required." }

        val userId = getCurrentUserId()
        tripRepository.getTripById(tripId)

        return supabase
            .from("trip_activities")
            .select {
                filter {
                    eq("trip_id", tripId)
                    eq("user_id", userId)
                }
                order(
                    column = "day_number",
                    order = Order.ASCENDING
                )
            }
            .decodeList<TripActivityRecord>()
            .sortedWith(
                compareBy<TripActivityRecord> { it.dayNumber }
                    .thenBy { it.activityTime?.take(5) ?: "99:99" }
                    .thenBy { it.createdAt }
            )
    }

    /**
     * Adds a custom activity without a destination record.
     * Multiple custom activities are allowed on the same day.
     */
    suspend fun addCustomActivity(
        tripId: String,
        dayNumber: Int,
        location: String,
        activityName: String,
        activityTime: String?,
        description: String?,
        transportation: String?,
        travelNotes: String?
    ) {
        require(tripId.isNotBlank()) { "Trip ID is required." }
        require(dayNumber > 0) { "Choose a valid itinerary day." }

        val cleanLocation = location.trim()
        val cleanActivityName = activityName.trim()
        require(cleanLocation.isNotEmpty()) { "Location is required." }
        require(cleanActivityName.isNotEmpty()) { "Activity name is required." }

        val normalizedTime = activityTime
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { LocalTime.parse(it).toString() }

        val userId = getCurrentUserId()
        val trip = tripRepository.getTripById(tripId)
        val tripDays = ChronoUnit.DAYS.between(
            LocalDate.parse(trip.startDate),
            LocalDate.parse(trip.endDate)
        ).toInt() + 1

        require(dayNumber <= tripDays) {
            "The selected day is outside this trip's date range."
        }

        val record = NewCustomTripActivityRecord(
            tripId = tripId,
            userId = userId,
            dayNumber = dayNumber,
            location = cleanLocation,
            activityName = cleanActivityName,
            activityTime = normalizedTime,
            description = description?.trim()?.takeIf { it.isNotEmpty() },
            transportation = transportation?.trim()?.takeIf { it.isNotEmpty() },
            travelNotes = travelNotes?.trim()?.takeIf { it.isNotEmpty() }
        )

        supabase
            .from("trip_activities")
            .insert(record)
    }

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
        val tripDays = ChronoUnit.DAYS.between(
            LocalDate.parse(trip.startDate),
            LocalDate.parse(trip.endDate)
        ).toInt() + 1

        require(dayNumber <= tripDays) {
            "The selected day is outside this trip's date range."
        }

        // Give the user a clear message before attempting the insert.
        // The database unique index remains the final protection against
        // two simultaneous requests creating the same destination entry.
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

package com.example.tripmate.fragments

import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.tripmate.MainActivity
import com.example.tripmate.R
import com.example.tripmate.data.AuthenticationRepository
import com.example.tripmate.data.TripRecord
import com.example.tripmate.data.TripRepository
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeFragment : Fragment(R.layout.fragment_home) {

    private val authRepository = AuthenticationRepository()
    private val tripRepository = TripRepository()

    private var selectedUpcomingTrip: TripRecord? = null

    private data class DatedTrip(
        val trip: TripRecord,
        val startDate: LocalDate,
        val endDate: LocalDate
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val greeting = view.findViewById<TextView>(R.id.tvHomeGreeting)
        greeting.text = "Hey there"
        loadUserGreeting(greeting)

        // Navigate to My Trips.
        view.findViewById<View>(R.id.btnMyTrips).setOnClickListener {
            (activity as? MainActivity)?.openTrips()
        }

        // Navigate to Explore.
        view.findViewById<View>(R.id.btnExplore).setOnClickListener {
            activity?.findViewById<View>(R.id.navExplore)?.performClick()
        }

        // Navigate to Expenses.
        view.findViewById<View>(R.id.btnExpenses).setOnClickListener {
            activity?.findViewById<View>(R.id.navExpenses)?.performClick()
        }

        // Open the exact trip displayed in the Upcoming Trip card.
        view.findViewById<Button>(R.id.btnViewTrip).setOnClickListener {
            selectedUpcomingTrip?.let { trip ->
                (activity as? MainActivity)?.openTripDetails(trip.id)
            }
        }

        // Both create-trip entry points open the existing Create Trip screen.
        view.findViewById<Button>(R.id.btnCreateTrip).setOnClickListener {
            (activity as? MainActivity)?.openCreateTrip()
        }
        view.findViewById<Button>(R.id.btnCreateFirstTrip).setOnClickListener {
            (activity as? MainActivity)?.openCreateTrip()
        }

        // View all opens the existing My Trips screen.
        view.findViewById<View>(R.id.btnViewAllTrips).setOnClickListener {
            (activity as? MainActivity)?.openTrips()
        }

        // Allow the user to retry if the Supabase request fails.
        view.findViewById<Button>(R.id.btnRetryUpcomingTrip).setOnClickListener {
            loadUpcomingTrip(view)
        }

        loadUpcomingTrip(view)
    }

    private fun loadUserGreeting(greeting: TextView) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val profile = withContext(Dispatchers.IO) {
                    authRepository.getCurrentProfile()
                }

                val fullName = profile?.fullName.orEmpty().trim()
                val firstName = fullName
                    .split(Regex("\\s+"))
                    .firstOrNull()
                    .orEmpty()

                greeting.text = if (firstName.isBlank()) {
                    "Hey there"
                } else {
                    "Hey, $firstName"
                }
            } catch (exception: Exception) {
                Log.w(TAG, "Unable to load the current user's greeting", exception)
                greeting.text = "Hey there"
            }
        }
    }

    private fun loadUpcomingTrip(root: View) {
        showLoadingState(root)

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val trips = withContext(Dispatchers.IO) {
                    tripRepository.getMyTrips()
                }

                val featuredTrip = findFeaturedTrip(trips)
                selectedUpcomingTrip = featuredTrip?.trip

                if (featuredTrip == null) {
                    showEmptyState(root)
                } else {
                    showTripState(root, featuredTrip)
                }
            } catch (exception: Exception) {
                Log.e(TAG, "Unable to load the user's upcoming trip", exception)
                selectedUpcomingTrip = null
                showErrorState(root)
            }
        }
    }

    /**
     * Prefer a trip that is currently in progress. Otherwise, show the future
     * trip with the nearest start date. Trips that have already ended are ignored.
     */
    private fun findFeaturedTrip(trips: List<TripRecord>): DatedTrip? {
        val today = LocalDate.now()

        val validTrips = trips.mapNotNull { trip ->
            val start = runCatching { LocalDate.parse(trip.startDate) }.getOrNull()
                ?: return@mapNotNull null
            val end = runCatching { LocalDate.parse(trip.endDate) }.getOrNull()
                ?: return@mapNotNull null

            if (end.isBefore(start) || end.isBefore(today)) {
                return@mapNotNull null
            }

            DatedTrip(
                trip = trip,
                startDate = start,
                endDate = end
            )
        }

        val inProgressTrip = validTrips
            .filter { !today.isBefore(it.startDate) && !today.isAfter(it.endDate) }
            .minByOrNull { it.startDate }

        if (inProgressTrip != null) {
            return inProgressTrip
        }

        return validTrips
            .filter { it.startDate.isAfter(today) }
            .minByOrNull { it.startDate }
    }

    private fun showLoadingState(root: View) {
        root.findViewById<View>(R.id.layoutUpcomingTripLoading).visibility = View.VISIBLE
        root.findViewById<View>(R.id.layoutUpcomingTripContent).visibility = View.GONE
        root.findViewById<View>(R.id.layoutNoUpcomingTrip).visibility = View.GONE
        root.findViewById<View>(R.id.layoutUpcomingTripError).visibility = View.GONE
    }

    private fun showTripState(root: View, datedTrip: DatedTrip) {
        val trip = datedTrip.trip
        val today = LocalDate.now()
        val isInProgress = !today.isBefore(datedTrip.startDate) &&
            !today.isAfter(datedTrip.endDate)

        root.findViewById<View>(R.id.layoutUpcomingTripLoading).visibility = View.GONE
        root.findViewById<View>(R.id.layoutUpcomingTripContent).visibility = View.VISIBLE
        root.findViewById<View>(R.id.layoutNoUpcomingTrip).visibility = View.GONE
        root.findViewById<View>(R.id.layoutUpcomingTripError).visibility = View.GONE

        root.findViewById<TextView>(R.id.tvUpcomingTripStatus).text =
            if (isInProgress) "IN PROGRESS" else "UPCOMING"

        root.findViewById<TextView>(R.id.tvUpcomingTripName).text =
            trip.tripName.trim().ifBlank { "Untitled trip" }

        val totalDays = ChronoUnit.DAYS.between(
            datedTrip.startDate,
            datedTrip.endDate
        ) + 1
        val durationText = if (totalDays == 1L) "1 day" else "$totalDays days"
        val dateRange = formatDateRange(datedTrip.startDate, datedTrip.endDate)

        root.findViewById<TextView>(R.id.tvUpcomingTripMeta).text =
            "$dateRange  ·  $durationText"

        root.findViewById<TextView>(R.id.tvUpcomingTripDestination).text =
            trip.destination.trim()
                .ifBlank { "Destination not specified" }
                .uppercase(Locale.getDefault())
    }

    private fun showEmptyState(root: View) {
        root.findViewById<View>(R.id.layoutUpcomingTripLoading).visibility = View.GONE
        root.findViewById<View>(R.id.layoutUpcomingTripContent).visibility = View.GONE
        root.findViewById<View>(R.id.layoutNoUpcomingTrip).visibility = View.VISIBLE
        root.findViewById<View>(R.id.layoutUpcomingTripError).visibility = View.GONE
    }

    private fun showErrorState(root: View) {
        root.findViewById<View>(R.id.layoutUpcomingTripLoading).visibility = View.GONE
        root.findViewById<View>(R.id.layoutUpcomingTripContent).visibility = View.GONE
        root.findViewById<View>(R.id.layoutNoUpcomingTrip).visibility = View.GONE
        root.findViewById<View>(R.id.layoutUpcomingTripError).visibility = View.VISIBLE
    }

    private fun formatDateRange(start: LocalDate, end: LocalDate): String {
        val dayMonthFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
        val fullFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
        val monthYearFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)

        return when {
            start.year == end.year && start.month == end.month -> {
                "${start.dayOfMonth}–${end.dayOfMonth} ${end.format(monthYearFormatter)}"
            }
            start.year == end.year -> {
                "${start.format(dayMonthFormatter)} – ${end.format(fullFormatter)}"
            }
            else -> {
                "${start.format(fullFormatter)} – ${end.format(fullFormatter)}"
            }
        }
    }

    private companion object {
        const val TAG = "HomeFragment"
    }
}

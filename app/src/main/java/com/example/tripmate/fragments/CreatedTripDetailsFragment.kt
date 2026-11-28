package com.example.tripmate.fragments

import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.tripmate.MainActivity
import com.example.tripmate.R
import com.example.tripmate.data.TripRecord
import com.example.tripmate.data.TripRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class CreatedTripDetailsFragment :
    Fragment(R.layout.fragment_create_trip_details) {

    private val repository = TripRepository()

    private val databaseDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
        }

    private val displayDateFormat =
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<View>(R.id.btnBackToTripsCreated)
            .setOnClickListener {
                (activity as? MainActivity)?.openTrips()
            }

        view.findViewById<View>(R.id.btnBackToTripsCreatedBottom)
            .setOnClickListener {
                (activity as? MainActivity)?.openTrips()
            }

        val tripId = arguments?.getString(ARG_TRIP_ID)

        if (tripId.isNullOrBlank()) {
            Toast.makeText(
                requireContext(),
                "Trip ID is missing.",
                Toast.LENGTH_LONG
            ).show()

            (activity as? MainActivity)?.openTrips()
            return
        }

        loadTripDetails(view, tripId)
    }

    private fun loadTripDetails(view: View, tripId: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val trip = withContext(Dispatchers.IO) {
                    repository.getTripById(tripId)
                }

                if (!isAdded) return@launch

                view.findViewById<View>(R.id.btnEditCreatedTrip)
                    .setOnClickListener {
                        (activity as? MainActivity)
                            ?.openCreateTrip(trip.id)
                    }

                displayTripDetails(view, trip)

            } catch (e: Exception) {
                if (!isAdded) return@launch

                Toast.makeText(
                    requireContext(),
                    e.message ?: "Unable to load trip information.",
                    Toast.LENGTH_LONG
                ).show()

                (activity as? MainActivity)?.openTrips()
            }
        }
    }

    private fun displayTripDetails(
        view: View,
        trip: TripRecord
    ) {
        val startDate = formatDate(trip.startDate)
        val endDate = formatDate(trip.endDate)

        val formattedBudget =
            NumberFormat.getCurrencyInstance(
                Locale("en", "MY")
            ).format(trip.budget)

        val duration = calculateDuration(
            trip.startDate,
            trip.endDate
        )

        val status = if (isCompleted(trip.endDate)) {
            "COMPLETED"
        } else {
            "UPCOMING"
        }

        view.findViewById<TextView>(
            R.id.tvCreatedTripStatus
        ).text = status

        view.findViewById<TextView>(
            R.id.tvCreatedTripName
        ).text = trip.tripName

        view.findViewById<TextView>(
            R.id.tvCreatedTripDestination
        ).text = trip.destination

        view.findViewById<TextView>(
            R.id.tvCreatedTripDates
        ).text = "$startDate - $endDate"

        view.findViewById<TextView>(
            R.id.tvCreatedTripDuration
        ).text = duration

        view.findViewById<TextView>(
            R.id.tvCreatedTripBudget
        ).text = formattedBudget

        view.findViewById<TextView>(
            R.id.tvCreatedTripNameInfo
        ).text = trip.tripName

        view.findViewById<TextView>(
            R.id.tvCreatedTripDestinationInfo
        ).text = trip.destination

        view.findViewById<TextView>(
            R.id.tvCreatedTripStartDate
        ).text = startDate

        view.findViewById<TextView>(
            R.id.tvCreatedTripEndDate
        ).text = endDate

        view.findViewById<TextView>(
            R.id.tvCreatedTripBudgetInfo
        ).text = formattedBudget
    }

    private fun formatDate(dateText: String): String {
        return try {
            val date = databaseDateFormat.parse(dateText)
                ?: return dateText

            displayDateFormat.format(date)
        } catch (e: Exception) {
            dateText
        }
    }

    private fun calculateDuration(
        startDateText: String,
        endDateText: String
    ): String {
        return try {
            val startDate = databaseDateFormat.parse(startDateText)
                ?: return "Unavailable"

            val endDate = databaseDateFormat.parse(endDateText)
                ?: return "Unavailable"

            val startCalendar = Calendar.getInstance().apply {
                time = startDate
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            val endCalendar = Calendar.getInstance().apply {
                time = endDate
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            if (endCalendar.before(startCalendar)) {
                return "Unavailable"
            }

            var days = 1

            while (startCalendar.before(endCalendar)) {
                startCalendar.add(Calendar.DAY_OF_YEAR, 1)
                days++
            }

            val nights = days - 1
            "$days days · $nights nights"

        } catch (e: Exception) {
            "Unavailable"
        }
    }

    private fun isCompleted(endDateText: String): Boolean {
        return try {
            val endDate = databaseDateFormat.parse(endDateText)
                ?: return false

            val today = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            endDate.before(today.time)
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        private const val ARG_TRIP_ID = "trip_id"

        fun newInstance(tripId: String): CreatedTripDetailsFragment {
            return CreatedTripDetailsFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_TRIP_ID, tripId)
                }
            }
        }
    }
}

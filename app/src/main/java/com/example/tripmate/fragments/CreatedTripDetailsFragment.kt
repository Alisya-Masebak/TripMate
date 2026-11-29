package com.example.tripmate.fragments

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.tripmate.MainActivity
import com.example.tripmate.R
import com.example.tripmate.data.TripActivityRecord
import com.example.tripmate.data.TripActivityRepository
import com.example.tripmate.data.TripRecord
import com.example.tripmate.data.TripRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

class CreatedTripDetailsFragment :
    Fragment(R.layout.fragment_create_trip_details) {

    private val repository = TripRepository()
    private val activityRepository = TripActivityRepository()

    private val displayDateFormat =
        DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)

    private val itineraryDateFormat =
        DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.ENGLISH)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<View>(R.id.btnBackToTripsCreated)
            .setOnClickListener { (activity as? MainActivity)?.openTrips() }

        view.findViewById<View>(R.id.btnBackToTripsCreatedBottom)
            .setOnClickListener { (activity as? MainActivity)?.openTrips() }

        val tripId = arguments?.getString(ARG_TRIP_ID)
        if (tripId.isNullOrBlank()) {
            showLoadError(view, "Trip ID is missing.")
            return
        }

        view.findViewById<View>(R.id.btnViewTripExpenses)
            .setOnClickListener {
                (activity as? MainActivity)?.openExpenses()
            }

        view.findViewById<View>(R.id.btnAddTripActivity)
            .setOnClickListener {
                parentFragmentManager.beginTransaction()
                    .replace(
                        R.id.fragmentContainer,
                        AddActivityFragment.newInstance(tripId)
                    )
                    .commit()
            }

        loadTripDetails(view, tripId)
    }

    private fun loadTripDetails(view: View, tripId: String) {
        val progress = view.findViewById<ProgressBar>(R.id.tripDetailsProgress)
        val content = view.findViewById<View>(R.id.tripDetailsScroll)
        val error = view.findViewById<TextView>(R.id.tripDetailsError)

        progress.visibility = View.VISIBLE
        content.visibility = View.GONE
        error.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val tripAndActivities = withContext(Dispatchers.IO) {
                    val trip = repository.getTripById(tripId)
                    val activities = activityRepository.getTripActivities(tripId)
                    trip to activities
                }

                if (!isAdded) return@launch

                val (trip, activities) = tripAndActivities

                view.findViewById<View>(R.id.btnEditCreatedTrip)
                    .setOnClickListener {
                        (activity as? MainActivity)?.openCreateTrip(trip.id)
                    }

                displayTripDetails(view, trip)
                renderDailyItinerary(
                    view.findViewById(R.id.itineraryDaysContainer),
                    trip,
                    activities
                )

                progress.visibility = View.GONE
                error.visibility = View.GONE
                content.visibility = View.VISIBLE

            } catch (e: Exception) {
                if (!isAdded) return@launch
                showLoadError(
                    view,
                    e.message ?: "Unable to load trip information."
                )
            }
        }
    }

    private fun displayTripDetails(view: View, trip: TripRecord) {
        val startDate = formatDate(trip.startDate)
        val endDate = formatDate(trip.endDate)
        val formattedBudget = NumberFormat.getCurrencyInstance(
            Locale("en", "MY")
        ).format(trip.budget)

        view.findViewById<TextView>(R.id.tvCreatedTripStatus).text =
            getTripStatus(trip)

        view.findViewById<TextView>(R.id.tvCreatedTripName).text = trip.tripName
        view.findViewById<TextView>(R.id.tvCreatedTripDestination).text = trip.destination
        view.findViewById<TextView>(R.id.tvCreatedTripDates).text =
            "$startDate - $endDate"
        view.findViewById<TextView>(R.id.tvCreatedTripDuration).text =
            calculateDuration(trip.startDate, trip.endDate)
        view.findViewById<TextView>(R.id.tvCreatedTripBudget).text = formattedBudget

        // Keep the existing detail IDs populated for compatibility with the project.
        view.findViewById<TextView>(R.id.tvCreatedTripNameInfo).text = trip.tripName
        view.findViewById<TextView>(R.id.tvCreatedTripDestinationInfo).text = trip.destination
        view.findViewById<TextView>(R.id.tvCreatedTripStartDate).text = startDate
        view.findViewById<TextView>(R.id.tvCreatedTripEndDate).text = endDate
        view.findViewById<TextView>(R.id.tvCreatedTripBudgetInfo).text = formattedBudget

        view.findViewById<TextView>(R.id.tvCreatedTripAbout).text =
            "Your saved travel plan for ${trip.destination}. Add activities to build your daily itinerary."
    }

    private fun renderDailyItinerary(
        container: LinearLayout,
        trip: TripRecord,
        activities: List<TripActivityRecord>
    ) {
        container.removeAllViews()

        val startDate = try {
            LocalDate.parse(trip.startDate)
        } catch (_: Exception) {
            container.addView(createMessageText("Trip dates are unavailable."))
            return
        }

        val endDate = try {
            LocalDate.parse(trip.endDate)
        } catch (_: Exception) {
            container.addView(createMessageText("Trip dates are unavailable."))
            return
        }

        val totalDays = ChronoUnit.DAYS.between(startDate, endDate).toInt() + 1
        if (totalDays <= 0) {
            container.addView(createMessageText("The trip date range is invalid."))
            return
        }

        val activitiesByDay = activities.groupBy { it.dayNumber }
        val firstDayWithActivities = activitiesByDay.keys.minOrNull() ?: 1

        for (dayNumber in 1..totalDays) {
            val date = startDate.plusDays((dayNumber - 1).toLong())
            val entries = activitiesByDay[dayNumber].orEmpty()
            val expandedByDefault = dayNumber == firstDayWithActivities

            container.addView(
                createDailyItineraryCard(
                    dayNumber = dayNumber,
                    dateLabel = date.format(itineraryDateFormat),
                    activities = entries,
                    initiallyExpanded = expandedByDefault
                )
            )
        }
    }

    private fun createDailyItineraryCard(
        dayNumber: Int,
        dateLabel: String,
        activities: List<TripActivityRecord>,
        initiallyExpanded: Boolean
    ): View {
        val context = requireContext()
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = roundedBackground(
                fillColor = Color.WHITE,
                strokeColor = Color.parseColor("#E8E0F0"),
                radiusDp = 18
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(12)
            }
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            contentDescription = if (initiallyExpanded) {
                "Collapse Day $dayNumber itinerary"
            } else {
                "Expand Day $dayNumber itinerary"
            }
        }

        val headerText = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )
        }

        val title = TextView(context).apply {
            text = "Day $dayNumber · $dateLabel"
            textSize = 14f
            setTextColor(Color.parseColor("#245B55"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

        val summary = TextView(context).apply {
            text = createDaySummary(activities)
            textSize = 14f
            setTextColor(Color.parseColor("#223838"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(8), 0, 0)
        }

        headerText.addView(title)
        headerText.addView(summary)

        val chevron = TextView(context).apply {
            text = if (initiallyExpanded) "⌃" else "⌄"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#245B55"))
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(32))
        }

        header.addView(headerText)
        header.addView(chevron)
        card.addView(header)

        val details = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (initiallyExpanded) View.VISIBLE else View.GONE
            setPadding(0, dp(12), 0, 0)
        }

        if (activities.isEmpty()) {
            details.addView(
                createMessageText("No activities planned for this day yet.")
            )
        } else {
            val firstLocation = activities.firstOrNull()?.location
            activities.forEachIndexed { index, activity ->
                if (index > 0) {
                    val divider = View(context).apply {
                        setBackgroundColor(Color.parseColor("#E8E0F0"))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            dp(1)
                        ).apply {
                            topMargin = dp(12)
                            bottomMargin = dp(12)
                        }
                    }
                    details.addView(divider)
                }
                details.addView(
                    createActivityDetails(
                        activity,
                        showLocation = index > 0 && activity.location != firstLocation
                    )
                )
            }
        }

        card.addView(details)

        header.setOnClickListener {
            val shouldExpand = details.visibility != View.VISIBLE
            details.visibility = if (shouldExpand) View.VISIBLE else View.GONE
            chevron.text = if (shouldExpand) "⌃" else "⌄"
            header.contentDescription = if (shouldExpand) {
                "Collapse Day $dayNumber itinerary"
            } else {
                "Expand Day $dayNumber itinerary"
            }
        }

        return card
    }

    private fun createActivityDetails(
        activity: TripActivityRecord,
        showLocation: Boolean
    ): View {
        val context = requireContext()
        val details = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val title = TextView(context).apply {
            val time = formatTime(activity.activityTime)
            text = if (time.isNullOrBlank()) {
                activity.activityName
            } else {
                "$time · ${activity.activityName}"
            }
            textSize = 14f
            setTextColor(Color.parseColor("#223838"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        details.addView(title)

        if (showLocation) {
            addOptionalDetail(details, activity.location, 12f, "#626975")
        }
        addOptionalDetail(details, activity.description, 13f, "#626975", topMarginDp = 6)
        addOptionalDetail(
            details,
            activity.transportation?.let { "Transport · $it" },
            12f,
            "#245B55",
            topMarginDp = 8
        )
        addOptionalDetail(
            details,
            activity.travelNotes?.let { "Travel notes · $it" },
            12f,
            "#626975",
            topMarginDp = 6
        )

        return details
    }

    private fun addOptionalDetail(
        parent: LinearLayout,
        text: String?,
        textSize: Float,
        color: String,
        topMarginDp: Int = 4
    ) {
        if (text.isNullOrBlank()) return

        val label = TextView(requireContext()).apply {
            this.text = text
            this.textSize = textSize
            setTextColor(Color.parseColor(color))
            setPadding(0, dp(topMarginDp), 0, 0)
        }
        parent.addView(label)
    }

    private fun createDaySummary(activities: List<TripActivityRecord>): String {
        val first = activities.firstOrNull()
            ?: return "No activities planned yet"

        return first.location
    }

    private fun createMessageText(message: String): TextView {
        return TextView(requireContext()).apply {
            text = message
            textSize = 13f
            setTextColor(Color.parseColor("#626975"))
            setPadding(0, dp(4), 0, dp(4))
        }
    }

    private fun roundedBackground(
        fillColor: Int,
        strokeColor: Int? = null,
        radiusDp: Int
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = dp(radiusDp).toFloat()
            strokeColor?.let { setStroke(dp(1), it) }
        }
    }

    private fun showLoadError(view: View, message: String) {
        view.findViewById<ProgressBar>(R.id.tripDetailsProgress)?.visibility = View.GONE
        view.findViewById<View>(R.id.tripDetailsScroll)?.visibility = View.GONE
        view.findViewById<TextView>(R.id.tripDetailsError)?.apply {
            text = message
            visibility = View.VISIBLE
        }
    }

    private fun getTripStatus(trip: TripRecord): String {
        return try {
            val today = LocalDate.now()
            val start = LocalDate.parse(trip.startDate)
            val end = LocalDate.parse(trip.endDate)

            when {
                today.isAfter(end) -> "Completed"
                !today.isBefore(start) && !today.isAfter(end) -> "Ongoing"
                else -> "Upcoming"
            }
        } catch (_: Exception) {
            "Upcoming"
        }
    }

    private fun formatDate(dateText: String): String {
        return try {
            LocalDate.parse(dateText).format(displayDateFormat)
        } catch (_: Exception) {
            dateText
        }
    }

    private fun calculateDuration(
        startDateText: String,
        endDateText: String
    ): String {
        return try {
            val start = LocalDate.parse(startDateText)
            val end = LocalDate.parse(endDateText)
            val days = ChronoUnit.DAYS.between(start, end).toInt() + 1

            if (days <= 0) return "Unavailable"
            val nights = days - 1
            "$days days · $nights nights"
        } catch (_: Exception) {
            "Unavailable"
        }
    }

    private fun formatTime(value: String?): String? {
        if (value.isNullOrBlank()) return null
        return value.trim().take(5).takeIf { it.isNotBlank() }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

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

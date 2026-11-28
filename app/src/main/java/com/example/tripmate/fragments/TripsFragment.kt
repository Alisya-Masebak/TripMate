package com.example.tripmate.fragments

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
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

class TripsFragment : Fragment(R.layout.fragment_trips) {

    private val repository = TripRepository()

    private var selectedFilter = "All trips"
    private var searchText = ""

    private data class TripCardItem(
        val trip: TripRecord,
        val card: LinearLayout
    )

    private val dynamicTripCards = mutableListOf<TripCardItem>()

    private val databaseDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
        }

    private val displayDateFormat =
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    private var isLoading = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val searchInput = view.findViewById<EditText>(R.id.etSearchTrips)

        view.findViewById<View>(R.id.btnTripDetails).setOnClickListener {
            (activity as? MainActivity)?.openTripDetails()
        }

        view.findViewById<View>(R.id.btnCreateTrip).setOnClickListener {
            (activity as? MainActivity)?.openCreateTrip()
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(
                s: CharSequence?, start: Int, count: Int, after: Int
            ) {}

            override fun onTextChanged(
                s: CharSequence?, start: Int, before: Int, count: Int
            ) {
                searchText = s?.toString()?.trim()?.lowercase() ?: ""
                updateTripVisibility(view)
            }

            override fun afterTextChanged(s: Editable?) {}
        })

        view.findViewById<TextView>(R.id.filterAll).setOnClickListener {
            selectFilter("All trips", view)
        }

        view.findViewById<TextView>(R.id.filterUpcoming).setOnClickListener {
            selectFilter("Upcoming", view)
        }

        view.findViewById<TextView>(R.id.filterCompleted).setOnClickListener {
            selectFilter("Completed", view)
        }

        updateFilterAppearance(view)
        loadTrips(view)
    }

    override fun onResume() {
        super.onResume()
        view?.let { loadTrips(it) }
    }

    private fun loadTrips(view: View) {
        if (isLoading) return

        isLoading = true

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val trips = withContext(Dispatchers.IO) {
                    repository.getMyTrips()
                }

                if (!isAdded) return@launch

                displaySavedTrips(view, trips)

            } catch (e: Exception) {
                if (!isAdded) return@launch

                Toast.makeText(
                    requireContext(),
                    e.message ?: "Unable to load your trips.",
                    Toast.LENGTH_LONG
                ).show()

                displaySavedTrips(view, emptyList())

            } finally {
                isLoading = false
            }
        }
    }

    private fun displaySavedTrips(
        view: View,
        trips: List<TripRecord>
    ) {
        val japanTripCard =
            view.findViewById<LinearLayout>(R.id.japanTripCard)

        val cardParent = japanTripCard.parent as? ViewGroup

        if (cardParent == null) {
            Toast.makeText(
                requireContext(),
                "Unable to display trips. Please check the trip card layout.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        // Remove cards from the previous database load.
        dynamicTripCards.forEach { item ->
            cardParent.removeView(item.card)
        }
        dynamicTripCards.clear()

        // Keep the original Japan demo card.
        var insertPosition = cardParent.indexOfChild(japanTripCard) + 1

        trips.forEach { trip ->
            val card = createTripCard(trip)

            val layoutParams = if (cardParent is LinearLayout) {
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dpToPx(14)
                }
            } else {
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }

            cardParent.addView(card, insertPosition, layoutParams)

            dynamicTripCards.add(TripCardItem(trip, card))
            insertPosition++
        }

        updateTripVisibility(view)
    }

    private fun createTripCard(trip: TripRecord): LinearLayout {
        val context = requireContext()

        val startDate = formatDate(trip.startDate)
        val endDate = formatDate(trip.endDate)

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL

            setPadding(
                dpToPx(18),
                dpToPx(18),
                dpToPx(18),
                dpToPx(18)
            )

            setBackgroundResource(R.drawable.bg_card_lavender)
            isClickable = true
            isFocusable = true

            setOnClickListener {
                (activity as? MainActivity)?.openTripDetails(trip.id)
            }
        }

        val statusText = TextView(context).apply {
            text = if (isCompleted(trip.endDate)) {
                "COMPLETED"
            } else {
                "UPCOMING"
            }
            textSize = 10f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(
                ContextCompat.getColor(context, R.color.tripmate_teal)
            )
            setBackgroundResource(R.drawable.bg_icon_circle)
            setPadding(
                dpToPx(12),
                dpToPx(5),
                dpToPx(12),
                dpToPx(5)
            )
        }

        val tripName = TextView(context).apply {
            text = trip.tripName
            textSize = 21f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(0xFF245B55.toInt())
            setPadding(0, dpToPx(14), 0, 0)
        }

        val destination = TextView(context).apply {
            text = trip.destination
            textSize = 14f
            setTextColor(0xFF858292.toInt())
            setPadding(0, dpToPx(7), 0, 0)
        }

        val dates = TextView(context).apply {
            text = "$startDate - $endDate"
            textSize = 12f
            setTextColor(0xFF858292.toInt())
            setPadding(0, dpToPx(7), 0, 0)
        }

        val budget = TextView(context).apply {
            text = "Budget: ${
                NumberFormat.getCurrencyInstance(
                    Locale("en", "MY")
                ).format(trip.budget)
            }"
            textSize = 13f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(0xFF245B55.toInt())
            setPadding(0, dpToPx(10), 0, 0)
        }

        card.addView(statusText)
        card.addView(tripName)
        card.addView(destination)
        card.addView(dates)
        card.addView(budget)

        return card
    }

    private fun selectFilter(filter: String, view: View) {
        selectedFilter = filter
        updateFilterAppearance(view)
        updateTripVisibility(view)
    }

    private fun updateFilterAppearance(view: View) {
        val filters = listOf(
            R.id.filterAll to "All trips",
            R.id.filterUpcoming to "Upcoming",
            R.id.filterCompleted to "Completed"
        )

        filters.forEach { (id, label) ->
            val filterView = view.findViewById<TextView>(id)
            val isSelected = selectedFilter == label

            filterView.setBackgroundResource(
                if (isSelected) {
                    R.drawable.bg_filter_selected
                } else {
                    R.drawable.bg_filter_unselected
                }
            )

            filterView.setTextColor(
                ContextCompat.getColor(
                    requireContext(),
                    if (isSelected) R.color.white
                    else R.color.tripmate_teal
                )
            )
        }
    }

    private fun updateTripVisibility(view: View) {
        val japanTripCard =
            view.findViewById<LinearLayout>(R.id.japanTripCard)

        val emptyState =
            view.findViewById<LinearLayout>(R.id.emptyTripsState)

        val japanSearchContent = """
            japan adventure tokyo osaka mount fuji kyoto nara
            8 days 7 nights 11 18 december dec 2026
        """.lowercase()

        val japanMatchesSearch =
            japanSearchContent.contains(searchText)

        val japanCompleted = isJapanTripCompleted()

        val japanMatchesFilter = when (selectedFilter) {
            "Upcoming" -> !japanCompleted
            "Completed" -> japanCompleted
            else -> true
        }

        val showJapanTrip = japanMatchesSearch && japanMatchesFilter

        view.findViewById<TextView>(R.id.tvJapanTripStatus).text =
            if (japanCompleted) "COMPLETED" else "UPCOMING"

        japanTripCard.visibility =
            if (showJapanTrip) View.VISIBLE else View.GONE

        var visibleTripCount = if (showJapanTrip) 1 else 0

        dynamicTripCards.forEach { item ->
            val trip = item.trip

            val searchableText = """
                ${trip.tripName}
                ${trip.destination}
                ${formatDate(trip.startDate)}
                ${formatDate(trip.endDate)}
            """.lowercase()

            val matchesSearch = searchableText.contains(searchText)
            val completed = isCompleted(trip.endDate)

            val matchesFilter = when (selectedFilter) {
                "Upcoming" -> !completed
                "Completed" -> completed
                else -> true
            }

            val shouldShow = matchesSearch && matchesFilter

            item.card.visibility =
                if (shouldShow) View.VISIBLE else View.GONE

            if (shouldShow) visibleTripCount++
        }

        emptyState.visibility =
            if (visibleTripCount == 0) View.VISIBLE else View.GONE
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

    private fun isJapanTripCompleted(): Boolean {
        return isCompleted("2026-12-18")
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }
}

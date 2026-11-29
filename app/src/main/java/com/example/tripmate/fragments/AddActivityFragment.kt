package com.example.tripmate.fragments

import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.tripmate.MainActivity
import com.example.tripmate.R
import com.example.tripmate.data.TripActivityRepository
import com.example.tripmate.data.TripRecord
import com.example.tripmate.data.TripRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

class AddActivityFragment : Fragment(R.layout.fragment_add_activity) {

    private val tripRepository = TripRepository()
    private val activityRepository = TripActivityRepository()

    private val dayLabelFormat =
        DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale.ENGLISH)

    private var loadedTrip: TripRecord? = null
    private var isSaving = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val tripId = arguments?.getString(ARG_TRIP_ID)
        view.findViewById<View>(R.id.btnBackAddActivity)
            .setOnClickListener { returnToTrip(tripId) }
        view.findViewById<View>(R.id.btnCancelActivity)
            .setOnClickListener { returnToTrip(tripId) }

        if (tripId.isNullOrBlank()) {
            showLoadError(view, "Trip ID is missing.")
            return
        }

        view.findViewById<View>(R.id.btnSaveActivity)
            .setOnClickListener { saveActivity(view, tripId) }

        loadTripForActivity(view, tripId)
    }

    private fun loadTripForActivity(view: View, tripId: String) {
        val progress = view.findViewById<ProgressBar>(R.id.addActivityProgress)
        val form = view.findViewById<ScrollView>(R.id.addActivityScroll)
        val actions = view.findViewById<View>(R.id.addActivityActions)
        val error = view.findViewById<TextView>(R.id.addActivityError)

        progress.visibility = View.VISIBLE
        form.visibility = View.GONE
        actions.visibility = View.GONE
        error.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val trip = withContext(Dispatchers.IO) {
                    tripRepository.getTripById(tripId)
                }

                if (!isAdded) return@launch
                loadedTrip = trip
                populateDayOptions(view, trip)

                view.findViewById<TextView>(R.id.tvAddActivityTripName).text =
                    trip.tripName

                progress.visibility = View.GONE
                form.visibility = View.VISIBLE
                actions.visibility = View.VISIBLE

            } catch (e: Exception) {
                if (!isAdded) return@launch
                showLoadError(
                    view,
                    e.message ?: "Unable to load trip information."
                )
            }
        }
    }

    private fun populateDayOptions(view: View, trip: TripRecord) {
        val startDate = LocalDate.parse(trip.startDate)
        val endDate = LocalDate.parse(trip.endDate)
        val totalDays = ChronoUnit.DAYS.between(startDate, endDate).toInt() + 1

        require(totalDays > 0) { "The trip date range is invalid." }

        val options = (1..totalDays).map { dayNumber ->
            val date = startDate.plusDays((dayNumber - 1).toLong())
            "Day $dayNumber · ${date.format(dayLabelFormat)}"
        }

        val spinner = view.findViewById<Spinner>(R.id.spinnerActivityDay)
        spinner.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            options
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }

        val requestedDay = arguments?.getInt(ARG_DAY_NUMBER, 1) ?: 1
        spinner.setSelection((requestedDay - 1).coerceIn(0, totalDays - 1))
        updateTripContext(view, trip, spinner.selectedItemPosition + 1)

        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                itemView: View?,
                position: Int,
                id: Long
            ) {
                updateTripContext(view, trip, position + 1)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun updateTripContext(view: View, trip: TripRecord, dayNumber: Int) {
        val date = LocalDate.parse(trip.startDate)
            .plusDays((dayNumber - 1).toLong())

        view.findViewById<TextView>(R.id.tvAddActivityTripDetails).text =
            "Day $dayNumber · ${date.format(dayLabelFormat)} · ${trip.destination}"
    }

    private fun saveActivity(view: View, tripId: String) {
        if (isSaving) return

        val trip = loadedTrip ?: return
        val dayNumber = view.findViewById<Spinner>(R.id.spinnerActivityDay)
            .selectedItemPosition + 1
        val locationField = view.findViewById<EditText>(R.id.etActivityLocation)
        val activityField = view.findViewById<EditText>(R.id.etActivityName)
        val timeField = view.findViewById<EditText>(R.id.etActivityTime)
        val descriptionField = view.findViewById<EditText>(R.id.etActivityDescription)
        val transportationField = view.findViewById<EditText>(R.id.etActivityTransportation)
        val travelNotesField = view.findViewById<EditText>(R.id.etActivityTravelNotes)

        val location = locationField.text.toString().trim()
        val activityName = activityField.text.toString().trim()
        val rawTime = timeField.text.toString().trim()

        if (location.isEmpty()) {
            locationField.error = "Location is required."
            locationField.requestFocus()
            return
        }

        if (activityName.isEmpty()) {
            activityField.error = "Activity name is required."
            activityField.requestFocus()
            return
        }

        val normalizedTime = if (rawTime.isBlank()) {
            null
        } else {
            try {
                LocalTime.parse(rawTime).toString()
            } catch (_: Exception) {
                timeField.error = "Enter time in HH:mm format."
                timeField.requestFocus()
                return
            }
        }

        isSaving = true
        val saveButton = view.findViewById<TextView>(R.id.btnSaveActivity)
        saveButton.isEnabled = false
        saveButton.text = "Saving..."

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    activityRepository.addCustomActivity(
                        tripId = tripId,
                        dayNumber = dayNumber,
                        location = location,
                        activityName = activityName,
                        activityTime = normalizedTime,
                        description = descriptionField.text.toString(),
                        transportation = transportationField.text.toString(),
                        travelNotes = travelNotesField.text.toString()
                    )
                }

                if (!isAdded) return@launch

                Toast.makeText(
                    requireContext(),
                    "Activity added to ${trip.tripName}.",
                    Toast.LENGTH_SHORT
                ).show()
                (activity as? MainActivity)?.openTripDetails(tripId)

            } catch (e: Exception) {
                if (!isAdded) return@launch
                Toast.makeText(
                    requireContext(),
                    e.message ?: "Unable to save this activity.",
                    Toast.LENGTH_LONG
                ).show()

            } finally {
                isSaving = false
                if (isAdded) {
                    saveButton.isEnabled = true
                    saveButton.text = "Save Activity"
                }
            }
        }
    }

    private fun showLoadError(view: View, message: String) {
        view.findViewById<ProgressBar>(R.id.addActivityProgress)?.visibility = View.GONE
        view.findViewById<ScrollView>(R.id.addActivityScroll)?.visibility = View.GONE
        view.findViewById<View>(R.id.addActivityActions)?.visibility = View.GONE
        view.findViewById<TextView>(R.id.addActivityError)?.apply {
            text = message
            visibility = View.VISIBLE
        }
    }

    private fun returnToTrip(tripId: String?) {
        if (tripId.isNullOrBlank()) {
            (activity as? MainActivity)?.openTrips()
        } else {
            (activity as? MainActivity)?.openTripDetails(tripId)
        }
    }

    companion object {
        private const val ARG_TRIP_ID = "trip_id"
        private const val ARG_DAY_NUMBER = "day_number"

        fun newInstance(
            tripId: String,
            dayNumber: Int = 1
        ): AddActivityFragment {
            return AddActivityFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_TRIP_ID, tripId)
                    putInt(ARG_DAY_NUMBER, dayNumber)
                }
            }
        }
    }
}

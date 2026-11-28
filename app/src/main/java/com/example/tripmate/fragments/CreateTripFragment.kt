package com.example.tripmate.fragments

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class CreateTripFragment : Fragment(R.layout.fragment_create_trip) {

    private val repository = TripRepository()

    private val displayDateFormat =
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).apply {
            isLenient = false
        }

    private val databaseDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
        }

    private var selectedStartDate: Calendar? = null
    private var selectedEndDate: Calendar? = null
    private var editingTrip: TripRecord? = null
    private var isSaving = false
    private var isLoading = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val tripNameInput = view.findViewById<EditText>(R.id.etTripName)
        val destinationInput = view.findViewById<EditText>(R.id.etDestination)
        val budgetInput = view.findViewById<EditText>(R.id.etBudget)

        val startDateText = view.findViewById<TextView>(R.id.tvStartDate)
        val endDateText = view.findViewById<TextView>(R.id.tvEndDate)

        val title = view.findViewById<TextView>(R.id.tvCreateTripTitle)
        val saveButton = view.findViewById<Button>(R.id.btnSaveTrip)
        val cancelButton = view.findViewById<Button>(R.id.btnCancelCreateTrip)

        val tripId = arguments?.getString(ARG_TRIP_ID)

        if (tripId != null) {
            title.text = "Edit Trip"
            saveButton.text = "Update Trip"
            loadTripForEditing(
                tripId,
                tripNameInput,
                destinationInput,
                budgetInput,
                startDateText,
                endDateText,
                saveButton
            )
        } else {
            title.text = "Create New Trip"
            saveButton.text = "Save Trip"
        }

        startDateText.setOnClickListener {
            showStartDatePicker(startDateText, endDateText)
        }

        endDateText.setOnClickListener {
            if (selectedStartDate == null) {
                Toast.makeText(
                    requireContext(),
                    "Please select the start date first.",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                showEndDatePicker(endDateText)
            }
        }

        saveButton.setOnClickListener {
            if (isSaving || isLoading) return@setOnClickListener

            val tripName = tripNameInput.text.toString().trim()
            val destination = destinationInput.text.toString().trim()
            val budget = budgetInput.text.toString().trim().toDoubleOrNull()

            if (tripName.isEmpty()) {
                tripNameInput.error = "Please enter a trip name."
                tripNameInput.requestFocus()
                return@setOnClickListener
            }

            if (destination.isEmpty()) {
                destinationInput.error = "Please enter a destination."
                destinationInput.requestFocus()
                return@setOnClickListener
            }

            val startDate = selectedStartDate
            if (startDate == null) {
                Toast.makeText(
                    requireContext(),
                    "Please select a start date.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val endDate = selectedEndDate
            if (endDate == null) {
                Toast.makeText(
                    requireContext(),
                    "Please select an end date.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            if (budget == null || !budget.isFinite() || budget <= 0.0) {
                budgetInput.error =
                    "Please enter a valid budget greater than RM0."
                budgetInput.requestFocus()
                return@setOnClickListener
            }

            if (endDate.before(startDate)) {
                Toast.makeText(
                    requireContext(),
                    "End date cannot be before the start date.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val startDateForDatabase =
                databaseDateFormat.format(startDate.time)

            val endDateForDatabase =
                databaseDateFormat.format(endDate.time)

            isSaving = true
            saveButton.isEnabled = false
            saveButton.text = "Saving..."

            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val existingTrip = editingTrip

                        if (existingTrip != null) {
                            repository.updateTrip(
                                tripId = existingTrip.id,
                                tripName = tripName,
                                destination = destination,
                                startDate = startDateForDatabase,
                                endDate = endDateForDatabase,
                                budget = budget
                            )
                        } else {
                            repository.createTrip(
                                tripName = tripName,
                                destination = destination,
                                startDate = startDateForDatabase,
                                endDate = endDateForDatabase,
                                budget = budget
                            )
                        }
                    }

                    if (!isAdded) return@launch

                    Toast.makeText(
                        requireContext(),
                        if (editingTrip != null) {
                            "Trip updated successfully!"
                        } else {
                            "Trip created successfully!"
                        },
                        Toast.LENGTH_SHORT
                    ).show()

                    if (editingTrip != null) {
                        (activity as? MainActivity)
                            ?.openTripDetails(editingTrip!!.id)
                    } else {
                        (activity as? MainActivity)?.openTrips()
                    }

                } catch (e: Exception) {
                    if (!isAdded) return@launch

                    Toast.makeText(
                        requireContext(),
                        e.message ?: "Unable to save trip. Please try again.",
                        Toast.LENGTH_LONG
                    ).show()

                } finally {
                    isSaving = false

                    if (isAdded) {
                        saveButton.isEnabled = !isLoading
                        saveButton.text = if (editingTrip != null) {
                            "Update Trip"
                        } else {
                            "Save Trip"
                        }
                    }
                }
            }
        }

        cancelButton.setOnClickListener {
            val existingTripId = editingTrip?.id ?: tripId

            if (existingTripId != null) {
                (activity as? MainActivity)
                    ?.openTripDetails(existingTripId)
            } else {
                (activity as? MainActivity)?.openTrips()
            }
        }
    }

    private fun loadTripForEditing(
        tripId: String,
        tripNameInput: EditText,
        destinationInput: EditText,
        budgetInput: EditText,
        startDateText: TextView,
        endDateText: TextView,
        saveButton: Button
    ) {
        isLoading = true
        saveButton.isEnabled = false
        saveButton.text = "Loading..."

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val trip = withContext(Dispatchers.IO) {
                    repository.getTripById(tripId)
                }

                if (!isAdded) return@launch

                editingTrip = trip

                tripNameInput.setText(trip.tripName)
                destinationInput.setText(trip.destination)
                budgetInput.setText(trip.budget.toString())

                selectedStartDate = parseDatabaseDate(trip.startDate)
                selectedEndDate = parseDatabaseDate(trip.endDate)

                startDateText.text = selectedStartDate?.let {
                    displayDateFormat.format(it.time)
                } ?: ""

                endDateText.text = selectedEndDate?.let {
                    displayDateFormat.format(it.time)
                } ?: ""

                if (selectedStartDate == null || selectedEndDate == null) {
                    throw IllegalStateException(
                        "The saved trip dates could not be read."
                    )
                }

            } catch (e: Exception) {
                if (!isAdded) return@launch

                Toast.makeText(
                    requireContext(),
                    e.message ?: "Unable to load trip information.",
                    Toast.LENGTH_LONG
                ).show()

                (activity as? MainActivity)?.openTrips()

            } finally {
                isLoading = false

                if (isAdded) {
                    saveButton.isEnabled = !isSaving
                    saveButton.text = "Update Trip"
                }
            }
        }
    }

    private fun parseDatabaseDate(dateText: String): Calendar? {
        return try {
            val date = databaseDateFormat.parse(dateText) ?: return null

            Calendar.getInstance().apply {
                time = date
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun showStartDatePicker(
        startDateText: TextView,
        endDateText: TextView
    ) {
        val calendar = selectedStartDate?.clone() as? Calendar
            ?: Calendar.getInstance()

        val dialog = DatePickerDialog(
            requireContext(),
            { _, year, month, dayOfMonth ->
                val selectedDate = Calendar.getInstance().apply {
                    set(year, month, dayOfMonth, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }

                selectedStartDate = selectedDate
                startDateText.text =
                    displayDateFormat.format(selectedDate.time)

                if (selectedEndDate != null &&
                    selectedEndDate!!.before(selectedDate)
                ) {
                    selectedEndDate = null
                    endDateText.text = ""
                    endDateText.hint = "Select end date"
                }
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        )

        dialog.show()
    }

    private fun showEndDatePicker(endDateText: TextView) {
        val startDate = selectedStartDate ?: return

        val calendar = selectedEndDate?.clone() as? Calendar
            ?: (startDate.clone() as Calendar)

        val dialog = DatePickerDialog(
            requireContext(),
            { _, year, month, dayOfMonth ->
                val selectedDate = Calendar.getInstance().apply {
                    set(year, month, dayOfMonth, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }

                if (selectedDate.before(startDate)) {
                    Toast.makeText(
                        requireContext(),
                        "End date cannot be before the start date.",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@DatePickerDialog
                }

                selectedEndDate = selectedDate
                endDateText.text =
                    displayDateFormat.format(selectedDate.time)
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        )

        dialog.datePicker.minDate = startDate.timeInMillis
        dialog.show()
    }

    companion object {
        private const val ARG_TRIP_ID = "trip_id"

        fun newInstance(tripId: String? = null): CreateTripFragment {
            return CreateTripFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_TRIP_ID, tripId)
                }
            }
        }
    }
}

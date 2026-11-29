package com.example.tripmate.fragments

import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import coil.load
import com.example.tripmate.MainActivity
import com.example.tripmate.R
import com.example.tripmate.data.DestinationRepository
import com.example.tripmate.data.TripActivityRepository
import com.example.tripmate.data.TripRecord
import com.example.tripmate.data.TripRepository
import com.example.tripmate.models.DestinationRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class DestinationDetailsFragment : Fragment(R.layout.fragment_destination_details) {

    private val destinationRepository = DestinationRepository()
    private val tripRepository = TripRepository()
    private val tripActivityRepository = TripActivityRepository()

    private var loadedDestination: DestinationRecord? = null
    private var isSavingItinerary = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<View>(R.id.btnBackDestinationDetails).setOnClickListener {
            (activity as? MainActivity)?.openExplore()
        }

        view.findViewById<View>(R.id.btnViewDestinationMap).setOnClickListener {
            openDestinationMap()
        }

        view.findViewById<View>(R.id.btnAddDestinationToItinerary).setOnClickListener {
            addDestinationToItinerary()
        }

        val destinationId = arguments?.getString(ARG_DESTINATION_ID)
        if (destinationId.isNullOrBlank()) {
            showError(view, "Destination information is missing.")
            return
        }

        loadDestination(view, destinationId)
    }

    private fun loadDestination(view: View, destinationId: String) {
        val progress = view.findViewById<ProgressBar>(R.id.progressDestinationDetails)
        val content = view.findViewById<View>(R.id.destinationDetailsContent)
        val actions = view.findViewById<View>(R.id.destinationDetailsActions)
        val error = view.findViewById<TextView>(R.id.tvDestinationDetailsError)

        loadedDestination = null
        content.visibility = View.GONE
        actions.visibility = View.GONE
        error.visibility = View.GONE
        progress.visibility = View.VISIBLE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val destination = withContext(Dispatchers.IO) {
                    destinationRepository.getDestinationById(destinationId)
                }

                if (!isAdded) return@launch

                if (!destination.isActive) {
                    showError(view, "This destination is no longer available.")
                    return@launch
                }

                loadedDestination = destination
                view.findViewById<TextView>(R.id.tvDestinationName).text = destination.name
                view.findViewById<TextView>(R.id.tvDestinationCountryCategory).text =
                    "${destination.country} · ${destination.category}"
                view.findViewById<TextView>(R.id.tvDestinationStory).text =
                    destination.description?.takeIf { it.isNotBlank() }
                        ?: "Explore the character, scenery and local highlights of ${destination.name}."
                view.findViewById<TextView>(R.id.tvDestinationLocation).text =
                    "${destination.name}, ${destination.country}"

                val hasCoordinates =
                    destination.latitude != null && destination.longitude != null
                view.findViewById<TextView>(R.id.tvDestinationCoordinates).text =
                    formatCoordinates(destination.latitude, destination.longitude)
                view.findViewById<View>(R.id.btnViewDestinationMap).isEnabled = hasCoordinates
                view.findViewById<TextView>(R.id.tvDestinationMapUnavailable).visibility =
                    if (hasCoordinates) View.GONE else View.VISIBLE

                val image = view.findViewById<ImageView>(R.id.ivDestinationDetails)
                image.setImageDrawable(null)
                destination.imageUrl?.takeIf { it.isNotBlank() }?.let { imageUrl ->
                    image.load(imageUrl) {
                        crossfade(true)
                        placeholder(android.R.color.darker_gray)
                        error(android.R.color.darker_gray)
                    }
                }

                content.visibility = View.VISIBLE
                actions.visibility = View.VISIBLE
            } catch (_: Exception) {
                if (isAdded) {
                    showError(view, "Unable to load destination details. Please try again.")
                }
            } finally {
                if (isAdded) progress.visibility = View.GONE
            }
        }
    }

    private fun formatCoordinates(latitude: Double?, longitude: Double?): String {
        if (latitude == null || longitude == null) return "Coordinates unavailable"
        val latDirection = if (latitude >= 0) "N" else "S"
        val longDirection = if (longitude >= 0) "E" else "W"
        return String.format(
            Locale.US,
            "%.4f° %s, %.4f° %s",
            kotlin.math.abs(latitude), latDirection,
            kotlin.math.abs(longitude), longDirection
        )
    }

    private fun openDestinationMap() {
        val destination = loadedDestination ?: return
        val latitude = destination.latitude
        val longitude = destination.longitude
        if (latitude == null || longitude == null) {
            Toast.makeText(
                requireContext(),
                "Map coordinates are unavailable for this destination.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val mapUri = Uri.parse(
            "geo:$latitude,$longitude?q=$latitude,$longitude(${Uri.encode(destination.name)})"
        )
        val mapIntent = Intent(Intent.ACTION_VIEW, mapUri)
        if (mapIntent.resolveActivity(requireContext().packageManager) != null) {
            startActivity(mapIntent)
        } else {
            val webMap = Uri.parse(
                "https://www.google.com/maps/search/?api=1&query=$latitude,$longitude"
            )
            startActivity(Intent(Intent.ACTION_VIEW, webMap))
        }
    }

    private fun addDestinationToItinerary() {
        if (isSavingItinerary) return

        val destination = loadedDestination ?: run {
            Toast.makeText(
                requireContext(),
                "Destination details are still loading.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val trips = withContext(Dispatchers.IO) {
                    tripRepository.getMyTrips()
                }
                if (!isAdded) return@launch

                if (trips.isEmpty()) {
                    AlertDialog.Builder(requireContext())
                        .setTitle("Create a trip first")
                        .setMessage("Add a trip before saving destinations to an itinerary.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Create trip") { _, _ ->
                            (activity as? MainActivity)?.openCreateTrip()
                        }
                        .show()
                    return@launch
                }

                val labels = trips.map { "${it.tripName} · ${it.destination}" }.toTypedArray()
                AlertDialog.Builder(requireContext())
                    .setTitle("Choose a trip")
                    .setItems(labels) { _, index ->
                        chooseItineraryDate(destination, trips[index])
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            } catch (exception: Exception) {
                if (isAdded) {
                    Toast.makeText(
                        requireContext(),
                        exception.message ?: "Unable to load your trips.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun chooseItineraryDate(destination: DestinationRecord, trip: TripRecord) {
        val start = try {
            LocalDate.parse(trip.startDate)
        } catch (_: Exception) {
            Toast.makeText(requireContext(), "The trip start date is invalid.", Toast.LENGTH_LONG).show()
            return
        }
        val end = try {
            LocalDate.parse(trip.endDate)
        } catch (_: Exception) {
            Toast.makeText(requireContext(), "The trip end date is invalid.", Toast.LENGTH_LONG).show()
            return
        }
        if (end.isBefore(start)) {
            Toast.makeText(requireContext(), "The trip date range is invalid.", Toast.LENGTH_LONG).show()
            return
        }

        val zone = ZoneId.systemDefault()
        val minMillis = start.atStartOfDay(zone).toInstant().toEpochMilli()
        val maxMillis = end.atStartOfDay(zone).toInstant().toEpochMilli()

        val picker = DatePickerDialog(
            requireContext(),
            { _, year, month, day ->
                val selectedDate = LocalDate.of(year, month + 1, day)
                val dayNumber = (
                    java.time.temporal.ChronoUnit.DAYS.between(start, selectedDate) + 1
                ).toInt()
                saveDestinationToTrip(destination, trip.id, dayNumber)
            },
            start.year,
            start.monthValue - 1,
            start.dayOfMonth
        )
        picker.datePicker.minDate = minMillis
        picker.datePicker.maxDate = maxMillis
        picker.setTitle("Choose itinerary date")
        picker.show()
    }

    private fun saveDestinationToTrip(
        destination: DestinationRecord,
        tripId: String,
        dayNumber: Int
    ) {
        if (isSavingItinerary) return
        isSavingItinerary = true

        val addButton = view?.findViewById<TextView>(R.id.btnAddDestinationToItinerary)
        addButton?.isEnabled = false
        addButton?.text = "Adding..."

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    tripActivityRepository.addDestinationToTrip(
                        tripId = tripId,
                        dayNumber = dayNumber,
                        destinationId = destination.id,
                        destinationName = destination.name,
                        country = destination.country,
                        description = destination.description,
                        imageUrl = destination.imageUrl
                    )
                }
                if (isAdded) {
                    Toast.makeText(
                        requireContext(),
                        "Added to your itinerary.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (exception: Exception) {
                if (isAdded) {
                    val errorMessage = exception.message.orEmpty()
                    val userMessage = if (
                        errorMessage.contains("23505") ||
                        errorMessage.contains("duplicate key", ignoreCase = true) ||
                        errorMessage.contains("unique constraint", ignoreCase = true)
                    ) {
                        "This destination is already in your itinerary for this day. You can add it on a different day."
                    } else {
                        exception.message ?: "Unable to add this destination."
                    }
                    Toast.makeText(
                        requireContext(),
                        userMessage,
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                isSavingItinerary = false
                if (isAdded) {
                    view?.findViewById<TextView>(R.id.btnAddDestinationToItinerary)?.apply {
                        isEnabled = true
                        text = "Add to Itinerary"
                    }
                }
            }
        }
    }

    private fun showError(view: View, message: String) {
        loadedDestination = null
        view.findViewById<View>(R.id.destinationDetailsContent).visibility = View.GONE
        view.findViewById<View>(R.id.destinationDetailsActions).visibility = View.GONE
        view.findViewById<View>(R.id.btnViewDestinationMap).isEnabled = false
        view.findViewById<TextView>(R.id.tvDestinationDetailsError).apply {
            text = message
            visibility = View.VISIBLE
        }
    }

    companion object {
        private const val ARG_DESTINATION_ID = "destination_id"

        fun newInstance(destinationId: String): DestinationDetailsFragment {
            return DestinationDetailsFragment().apply {
                arguments = Bundle().apply { putString(ARG_DESTINATION_ID, destinationId) }
            }
        }
    }
}

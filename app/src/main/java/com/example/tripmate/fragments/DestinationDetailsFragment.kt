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
            showError(view)
            return
        }

        loadDestination(view, destinationId)
    }

    private fun loadDestination(view: View, destinationId: String) {
        val progress = view.findViewById<ProgressBar>(R.id.progressDestinationDetails)
        val error = view.findViewById<TextView>(R.id.tvDestinationDetailsError)
        progress.visibility = View.VISIBLE
        error.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val destination = withContext(Dispatchers.IO) {
                    destinationRepository.getDestinationById(destinationId)
                }

                if (!isAdded) return@launch
                if (!destination.isActive) {
                    showError(view)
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

                val coordinates = formatCoordinates(
                    destination.latitude,
                    destination.longitude
                )
                view.findViewById<TextView>(R.id.tvDestinationCoordinates).text = coordinates
                view.findViewById<View>(R.id.btnViewDestinationMap).isEnabled =
                    destination.latitude != null && destination.longitude != null
                view.findViewById<TextView>(R.id.tvDestinationMapUnavailable).visibility =
                    if (destination.latitude == null || destination.longitude == null) View.VISIBLE
                    else View.GONE

                val image = view.findViewById<ImageView>(R.id.ivDestinationDetails)
                destination.imageUrl?.takeIf { it.isNotBlank() }?.let { imageUrl ->
                    image.load(imageUrl) {
                        crossfade(true)
                        placeholder(android.R.color.darker_gray)
                        error(android.R.color.darker_gray)
                    }
                }
            } catch (_: Exception) {
                if (isAdded) showError(view)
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
            Toast.makeText(requireContext(), "Map coordinates are unavailable for this destination.", Toast.LENGTH_SHORT).show()
            return
        }

        val mapUri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude(${Uri.encode(destination.name)})")
        val mapIntent = Intent(Intent.ACTION_VIEW, mapUri)
        if (mapIntent.resolveActivity(requireContext().packageManager) != null) {
            startActivity(mapIntent)
        } else {
            val webMap = Uri.parse("https://www.google.com/maps/search/?api=1&query=$latitude,$longitude")
            startActivity(Intent(Intent.ACTION_VIEW, webMap))
        }
    }

    private fun addDestinationToItinerary() {
        val destination = loadedDestination ?: run {
            Toast.makeText(requireContext(), "Destination details are still loading.", Toast.LENGTH_SHORT).show()
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val trips = withContext(Dispatchers.IO) { tripRepository.getMyTrips() }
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
        val start = try { LocalDate.parse(trip.startDate) } catch (_: Exception) { return }
        val end = try { LocalDate.parse(trip.endDate) } catch (_: Exception) { return }
        if (end.isBefore(start)) return

        val initial = start
        val zone = ZoneId.systemDefault()
        val minMillis = start.atStartOfDay(zone).toInstant().toEpochMilli()
        val maxMillis = end.atStartOfDay(zone).toInstant().toEpochMilli()

        val picker = DatePickerDialog(
            requireContext(),
            { _, year, month, day ->
                val selectedDate = LocalDate.of(year, month + 1, day)
                val dayNumber = (java.time.temporal.ChronoUnit.DAYS.between(start, selectedDate) + 1).toInt()
                saveDestinationToTrip(destination, trip.id, dayNumber)
            },
            initial.year,
            initial.monthValue - 1,
            initial.dayOfMonth
        )
        picker.datePicker.minDate = minMillis
        picker.datePicker.maxDate = maxMillis
        picker.setTitle("Choose itinerary date")
        picker.show()
    }

    private fun saveDestinationToTrip(destination: DestinationRecord, tripId: String, dayNumber: Int) {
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
                    Toast.makeText(requireContext(), "Added to your itinerary.", Toast.LENGTH_SHORT).show()
                }
            } catch (exception: Exception) {
                if (isAdded) {
                    Toast.makeText(
                        requireContext(),
                        exception.message ?: "Unable to add this destination.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun showError(view: View) {
        view.findViewById<TextView>(R.id.tvDestinationDetailsError).visibility = View.VISIBLE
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

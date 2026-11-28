package com.example.tripmate.fragments

import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import coil.load
import com.example.tripmate.MainActivity
import com.example.tripmate.R
import com.example.tripmate.data.DestinationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DestinationDetailsFragment :
    Fragment(R.layout.fragment_destination_details) {

    private val repository = DestinationRepository()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<TextView>(R.id.btnBackDestinationDetails)
            .setOnClickListener {
                (activity as? MainActivity)?.openExplore()
            }

        val destinationId =
            arguments?.getString(ARG_DESTINATION_ID)

        if (destinationId.isNullOrBlank()) {
            showError(view)
            return
        }

        loadDestination(view, destinationId)
    }

    private fun loadDestination(
        view: View,
        destinationId: String
    ) {
        val progress =
            view.findViewById<ProgressBar>(
                R.id.progressDestinationDetails
            )

        val error =
            view.findViewById<TextView>(
                R.id.tvDestinationDetailsError
            )

        progress.visibility = View.VISIBLE
        error.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val destination = withContext(Dispatchers.IO) {
                    repository.getDestinationById(destinationId)
                }

                if (!isAdded) return@launch

                // Do not show inactive destinations to travellers.
                if (!destination.isActive) {
                    showError(view)
                    return@launch
                }

                view.findViewById<TextView>(
                    R.id.tvDestinationName
                ).text = destination.name

                view.findViewById<TextView>(
                    R.id.tvDestinationCountry
                ).text = destination.country

                view.findViewById<TextView>(
                    R.id.tvDestinationCategory
                ).text = destination.category.uppercase()

                view.findViewById<TextView>(
                    R.id.tvDestinationDescription
                ).text = destination.description
                    ?.takeIf { it.isNotBlank() }
                    ?: "No description is available for this destination yet."

                val image = view.findViewById<ImageView>(
                    R.id.ivDestinationDetails
                )

                destination.imageUrl
                    ?.takeIf { it.isNotBlank() }
                    ?.let { imageUrl ->
                        image.load(imageUrl) {
                            crossfade(true)
                            placeholder(android.R.color.darker_gray)
                            error(android.R.color.darker_gray)
                        }
                    }

            } catch (exception: Exception) {
                showError(view)

            } finally {
                progress.visibility = View.GONE
            }
        }
    }

    private fun showError(view: View) {
        view.findViewById<TextView>(
            R.id.tvDestinationDetailsError
        ).visibility = View.VISIBLE
    }

    companion object {
        private const val ARG_DESTINATION_ID = "destination_id"

        fun newInstance(
            destinationId: String
        ): DestinationDetailsFragment {
            return DestinationDetailsFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_DESTINATION_ID, destinationId)
                }
            }
        }
    }
}

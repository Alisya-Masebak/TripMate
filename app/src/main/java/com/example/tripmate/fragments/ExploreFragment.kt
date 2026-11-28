package com.example.tripmate.fragments

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import coil.load
import com.example.tripmate.MainActivity
import com.example.tripmate.R
import com.example.tripmate.data.DestinationRepository
import com.example.tripmate.models.DestinationRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ExploreFragment : Fragment(R.layout.fragment_explore) {

    private val repository = DestinationRepository()

    private var selectedCategory = "All"
    private var searchText = ""
    private var allDestinations = listOf<DestinationRecord>()

    private lateinit var destinationGrid: GridLayout
    private lateinit var progressExplore: ProgressBar
    private lateinit var noDestinations: TextView
    private lateinit var errorMessage: TextView

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        destinationGrid = view.findViewById(R.id.destinationGrid)
        progressExplore = view.findViewById(R.id.progressExplore)
        noDestinations = view.findViewById(R.id.tvNoDestinations)
        errorMessage = view.findViewById(R.id.tvExploreError)

        setupSearch(view)
        setupCategoryFilters(view)
        loadDestinations()
    }

    // --------------------------------------------------
    // SEARCH DESTINATIONS
    // --------------------------------------------------

    private fun setupSearch(view: View) {

        val searchInput =
            view.findViewById<EditText>(R.id.etSearchDestinations)

        searchInput.addTextChangedListener(
            object : android.text.TextWatcher {

                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int
                ) = Unit

                override fun onTextChanged(
                    s: CharSequence?,
                    start: Int,
                    before: Int,
                    count: Int
                ) {
                    searchText = s?.toString()?.trim().orEmpty()
                    renderDestinations()
                }

                override fun afterTextChanged(
                    s: android.text.Editable?
                ) = Unit
            }
        )
    }

    // --------------------------------------------------
    // CATEGORY FILTERS
    // --------------------------------------------------

    private fun setupCategoryFilters(view: View) {

        val categories = listOf(
            R.id.categoryAll to "All",
            R.id.categoryNature to "Nature",
            R.id.categoryCulture to "Culture",
            R.id.categoryCity to "City"
        )

        categories.forEach { (id, category) ->

            view.findViewById<TextView>(id).setOnClickListener {

                selectedCategory = category

                updateCategoryAppearance(view)
                renderDestinations()
            }
        }

        updateCategoryAppearance(view)
    }

    private fun updateCategoryAppearance(view: View) {

        val categories = listOf(
            R.id.categoryAll to "All",
            R.id.categoryNature to "Nature",
            R.id.categoryCulture to "Culture",
            R.id.categoryCity to "City"
        )

        categories.forEach { (id, category) ->

            val chip = view.findViewById<TextView>(id)
            val selected = selectedCategory == category

            chip.setBackgroundResource(
                if (selected) {
                    R.drawable.bg_filter_selected
                } else {
                    R.drawable.bg_filter_unselected
                }
            )

            chip.setTextColor(
                if (selected) {
                    Color.WHITE
                } else {
                    Color.rgb(36, 91, 85)
                }
            )
        }
    }

    // --------------------------------------------------
    // LOAD ACTIVE DESTINATIONS FROM SUPABASE
    // --------------------------------------------------

    private fun loadDestinations() {

        progressExplore.visibility = View.VISIBLE
        errorMessage.visibility = View.GONE
        noDestinations.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {

            try {

                val destinations = withContext(Dispatchers.IO) {
                    repository.getActiveDestinations()
                }

                allDestinations = destinations

                renderDestinations()

            } catch (exception: Exception) {

                destinationGrid.removeAllViews()

                noDestinations.visibility = View.GONE

                errorMessage.text =
                    "Unable to load destinations. Please try again."

                errorMessage.visibility = View.VISIBLE

            } finally {

                progressExplore.visibility = View.GONE
            }
        }
    }

    // --------------------------------------------------
    // FILTER AND DISPLAY DESTINATIONS
    // --------------------------------------------------

    private fun renderDestinations() {

        if (!isAdded || !::destinationGrid.isInitialized) return

        destinationGrid.removeAllViews()

        val filteredDestinations = allDestinations.filter { destination ->

            val matchesCategory =
                selectedCategory == "All" ||
                        destination.category.equals(
                            selectedCategory,
                            ignoreCase = true
                        )

            val matchesSearch =
                destination.name.contains(
                    searchText,
                    ignoreCase = true
                ) ||
                        destination.country.contains(
                            searchText,
                            ignoreCase = true
                        )

            matchesCategory && matchesSearch
        }

        noDestinations.visibility =
            if (filteredDestinations.isEmpty()) {
                View.VISIBLE
            } else {
                View.GONE
            }

        filteredDestinations.forEachIndexed { index, destination ->

            destinationGrid.addView(
                createDestinationCard(destination, index)
            )
        }
    }

    // --------------------------------------------------
    // CREATE DESTINATION CARD
    // --------------------------------------------------

    private fun createDestinationCard(
        destination: DestinationRecord,
        index: Int
    ): View {

        val context = requireContext()

        val card = LinearLayout(context).apply {

            orientation = LinearLayout.VERTICAL

            setPadding(
                dp(9),
                dp(9),
                dp(9),
                dp(11)
            )

            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(16).toFloat()
            }

            clipToOutline = true
            elevation = dp(2).toFloat()
        }

        // Destination image
        val image = ImageView(context).apply {

            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(112)
            )

            scaleType = ImageView.ScaleType.CENTER_CROP

            contentDescription =
                "${destination.name}, ${destination.country}"

            background = GradientDrawable().apply {
                setColor(Color.rgb(232, 229, 238))
                cornerRadius = dp(11).toFloat()
            }

            clipToOutline = true

            destination.imageUrl
                ?.takeIf { it.isNotBlank() }
                ?.let { imageUrl ->

                    load(imageUrl) {
                        crossfade(true)
                        placeholder(android.R.color.darker_gray)
                        error(android.R.color.darker_gray)
                    }
                }
        }

        // Destination name
        val name = TextView(context).apply {

            text = destination.name

            setTextColor(Color.rgb(36, 91, 85))

            textSize = 15f

            setTypeface(typeface, Typeface.BOLD)

            maxLines = 1

            ellipsize =
                android.text.TextUtils.TruncateAt.END

            setPadding(0, dp(9), 0, 0)
        }

        // Destination country
        val country = TextView(context).apply {

            text = destination.country

            setTextColor(Color.rgb(133, 128, 146))

            textSize = 12f

            maxLines = 1

            ellipsize =
                android.text.TextUtils.TruncateAt.END

            setPadding(0, dp(3), 0, 0)
        }

        // Destination category
        val category = TextView(context).apply {

            text = destination.category.uppercase()

            setTextColor(Color.rgb(75, 126, 117))

            textSize = 10f

            setTypeface(typeface, Typeface.BOLD)

            setPadding(0, dp(7), 0, 0)
        }

        // Add card components
        card.addView(image)
        card.addView(name)
        card.addView(country)
        card.addView(category)

        // Open destination details when card is selected
        card.setOnClickListener {

            (activity as? MainActivity)
                ?.openDestinationDetails(destination.id)
        }

        // Two-column grid positioning
        val column = index % 2

        val params = GridLayout.LayoutParams(
            GridLayout.spec(index / 2),
            GridLayout.spec(column, 1f)
        ).apply {

            width = 0

            height = GridLayout.LayoutParams.WRAP_CONTENT

            setMargins(
                dp(5),
                dp(6),
                dp(5),
                dp(10)
            )
        }

        card.layoutParams = params

        return card
    }

    // --------------------------------------------------
    // CONVERT DP TO PIXELS
    // --------------------------------------------------

    private fun dp(value: Int): Int {

        return (
                value * resources.displayMetrics.density
                ).toInt()
    }
}

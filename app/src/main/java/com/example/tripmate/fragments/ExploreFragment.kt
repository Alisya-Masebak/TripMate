package com.example.tripmate.fragments

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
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

    private lateinit var destinationGrid: LinearLayout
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
        setupSeeAll(view)
        loadDestinations()
    }

    // --------------------------------------------------
    // SEARCH DESTINATIONS
    // --------------------------------------------------

    private fun setupSearch(view: View) {
        val searchInput = view.findViewById<EditText>(R.id.etSearchDestinations)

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

                override fun afterTextChanged(s: android.text.Editable?) = Unit
            }
        )
    }

    // --------------------------------------------------
    // CATEGORY FILTERS
    // --------------------------------------------------

    private fun setupCategoryFilters(view: View) {
        categoryViews().forEach { (id, category) ->
            view.findViewById<TextView>(id).setOnClickListener {
                selectedCategory = category
                updateCategoryAppearance(view)
                renderDestinations()
            }
        }

        updateCategoryAppearance(view)
    }

    private fun categoryViews(): List<Pair<Int, String>> {
        return listOf(
            R.id.categoryAll to "All",
            R.id.categoryNature to "Nature",
            R.id.categoryCulture to "Culture",
            R.id.categoryCity to "City"
        )
    }

    private fun updateCategoryAppearance(view: View) {
        categoryViews().forEach { (id, category) ->
            val chip = view.findViewById<TextView>(id)
            val selected = selectedCategory == category

            chip.setBackgroundResource(
                if (selected) R.drawable.bg_filter_selected
                else R.drawable.bg_filter_unselected
            )

            chip.setTextColor(
                if (selected) Color.WHITE else Color.rgb(36, 91, 85)
            )
            chip.setTypeface(
                null,
                if (selected) Typeface.BOLD else Typeface.NORMAL
            )
        }
    }

    // --------------------------------------------------
    // SEE ALL — RESET SEARCH AND CATEGORY FILTERS
    // --------------------------------------------------

    private fun setupSeeAll(view: View) {
        view.findViewById<TextView>(R.id.tvSeeAllDestinations).setOnClickListener {
            selectedCategory = "All"
            searchText = ""

            view.findViewById<EditText>(R.id.etSearchDestinations).text.clear()
            updateCategoryAppearance(view)
            renderDestinations()

            view.findViewById<ScrollView>(R.id.scrollExplore).smoothScrollTo(
                0,
                view.findViewById<LinearLayout>(R.id.destinationGrid).top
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
            } catch (_: Exception) {
                destinationGrid.removeAllViews()
                noDestinations.visibility = View.GONE
                errorMessage.text = "Unable to load destinations. Please try again."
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
                    destination.category.equals(selectedCategory, ignoreCase = true)

            val matchesSearch =
                destination.name.contains(searchText, ignoreCase = true) ||
                    destination.country.contains(searchText, ignoreCase = true) ||
                    destination.description.orEmpty().contains(searchText, ignoreCase = true)

            matchesCategory && matchesSearch
        }

        noDestinations.visibility =
            if (filteredDestinations.isEmpty()) View.VISIBLE else View.GONE

        filteredDestinations.chunked(2).forEach { destinationsInRow ->
            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(20)
                }
            }

            val firstCard = createDestinationCard(destinationsInRow[0])
            (firstCard.layoutParams as LinearLayout.LayoutParams).marginEnd = dp(12)
            row.addView(firstCard)

            if (destinationsInRow.size == 2) {
                row.addView(createDestinationCard(destinationsInRow[1]))
            } else {
                // Keep a single final card aligned to the first column.
                row.addView(
                    View(requireContext()),
                    LinearLayout.LayoutParams(0, dp(178), 1f)
                )
            }

            destinationGrid.addView(row)
        }
    }

    // --------------------------------------------------
    // CREATE A FIGMA-SIZED DESTINATION CARD
    // --------------------------------------------------

    private fun createDestinationCard(destination: DestinationRecord): LinearLayout {
        val context = requireContext()

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, dp(178), 1f)
            setPadding(dp(8), dp(8), dp(8), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.rgb(228, 220, 236))
            }
            clipToOutline = true
            elevation = dp(1).toFloat()
            isClickable = true
            isFocusable = true
            contentDescription = "${destination.name}, ${destination.country}"
        }

        val image = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(104)
            )
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "${destination.name} destination image"
            background = GradientDrawable().apply {
                setColor(Color.rgb(232, 229, 238))
                cornerRadius = dp(13).toFloat()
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

        val category = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(12)
            ).apply {
                topMargin = dp(6)
            }
            text = destination.category.uppercase()
            setTextColor(Color.rgb(75, 126, 117))
            textSize = 9f
            letterSpacing = 0.06f
            setTypeface(typeface, Typeface.BOLD)
            includeFontPadding = false
            maxLines = 1
        }

        val titleText = if (destination.name.contains(destination.country, ignoreCase = true)) {
            destination.name
        } else {
            "${destination.name}, ${destination.country}"
        }

        val name = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(18)
            ).apply {
                topMargin = dp(5)
            }
            text = titleText
            setTextColor(Color.rgb(36, 91, 85))
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            includeFontPadding = false
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }

        val description = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(12)
            ).apply {
                topMargin = dp(3)
            }
            text = destination.description
                ?.replace(Regex("\\s+"), " ")
                ?.trim()
                .orEmpty()
            setTextColor(Color.rgb(133, 130, 146))
            textSize = 9f
            includeFontPadding = false
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }

        card.addView(image)
        card.addView(category)
        card.addView(name)
        card.addView(description)

        card.setOnClickListener {
            (activity as? MainActivity)?.openDestinationDetails(destination.id)
        }

        return card
    }

    // --------------------------------------------------
    // CONVERT DP TO PIXELS
    // --------------------------------------------------

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}

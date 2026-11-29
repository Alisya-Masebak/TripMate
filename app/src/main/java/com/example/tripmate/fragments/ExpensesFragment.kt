package com.example.tripmate.fragments

import android.app.AlertDialog
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.tripmate.MainActivity
import com.example.tripmate.R
import com.example.tripmate.data.ExpenseRecord
import com.example.tripmate.data.ExpenseRepository
import com.example.tripmate.data.TripRecord
import com.example.tripmate.data.TripRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale

class ExpensesFragment : Fragment(R.layout.fragment_expenses) {

    private val tripRepository = TripRepository()
    private val expenseRepository = ExpenseRepository()

    private var selectedTripId: String? = null
    private var availableTrips: List<TripRecord> = emptyList()
    private var isLoading = false

    private lateinit var contentExpenses: View
    private lateinit var noTripState: View
    private lateinit var progress: ProgressBar
    private lateinit var totalSpent: TextView
    private lateinit var budgetLine: TextView
    private lateinit var remaining: TextView
    private lateinit var budgetProgress: ProgressBar
    private lateinit var categoryRows: LinearLayout
    private lateinit var recentExpenses: LinearLayout
    private lateinit var emptyExpenses: TextView

    private val categories = listOf(
        "Food & Drinks",
        "Transport",
        "Stay & Activities",
        "Other"
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        selectedTripId = arguments?.getString(ARG_TRIP_ID)
        contentExpenses = view.findViewById(R.id.contentExpenses)
        noTripState = view.findViewById(R.id.tvExpensesNoTrip)
        progress = view.findViewById(R.id.progressExpenses)
        totalSpent = view.findViewById(R.id.tvExpenseSpent)
        budgetLine = view.findViewById(R.id.tvExpenseBudgetLine)
        remaining = view.findViewById(R.id.tvExpenseRemaining)
        budgetProgress = view.findViewById(R.id.progressExpenseBudget)
        categoryRows = view.findViewById(R.id.categoryExpenseRows)
        recentExpenses = view.findViewById(R.id.recentExpensesContainer)
        emptyExpenses = view.findViewById(R.id.tvExpenseEmpty)

        view.findViewById<View>(R.id.btnChangeExpenseTrip).setOnClickListener {
            showTripPicker()
        }
        view.findViewById<View>(R.id.btnAddExpense).setOnClickListener {
            selectedTripId?.let { (activity as? MainActivity)?.openAddExpense(it) }
        }
        view.findViewById<View>(R.id.btnCreateTripFromExpenses).setOnClickListener {
            (activity as? MainActivity)?.openCreateTrip()
        }

        loadTripsAndExpenses()
    }

    override fun onResume() {
        super.onResume()
        if (view != null && !isLoading) loadTripsAndExpenses()
    }

    private fun loadTripsAndExpenses() {
        if (!isAdded || isLoading) return
        isLoading = true
        progress.visibility = View.VISIBLE
        contentExpenses.visibility = View.GONE
        noTripState.visibility = View.GONE
        view?.findViewById<TextView>(R.id.tvExpensesError)?.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val trips = withContext(Dispatchers.IO) { tripRepository.getMyTrips() }
                availableTrips = trips

                if (trips.isEmpty()) {
                    selectedTripId = null
                    noTripState.visibility = View.VISIBLE
                    view?.findViewById<View>(R.id.btnAddExpense)?.visibility = View.GONE
                    return@launch
                }

                val selectedTrip = trips.firstOrNull { it.id == selectedTripId }
                    ?: trips.first()
                selectedTripId = selectedTrip.id

                val expenses = withContext(Dispatchers.IO) {
                    expenseRepository.getExpensesForTrip(selectedTrip.id)
                }

                if (!isAdded) return@launch
                displayExpenses(selectedTrip, expenses)
            } catch (exception: Exception) {
                if (isAdded) {
                    view?.findViewById<TextView>(R.id.tvExpensesError)?.apply {
                        text = exception.message ?: "Unable to load trip expenses. Please try again."
                        visibility = View.VISIBLE
                    }
                    Toast.makeText(
                        requireContext(),
                        exception.message ?: "Unable to load trip expenses.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                if (isAdded) {
                    progress.visibility = View.GONE
                    isLoading = false
                }
            }
        }
    }

    private fun displayExpenses(trip: TripRecord, expenses: List<ExpenseRecord>) {
        val spent = expenses.sumOf { it.amount }
        val remainingAmount = trip.budget - spent

        contentExpenses.visibility = View.VISIBLE
        noTripState.visibility = View.GONE
        view?.findViewById<View>(R.id.btnAddExpense)?.visibility = View.VISIBLE
        view?.findViewById<TextView>(R.id.tvExpensesSubtitle)?.text =
            "Track spending for ${trip.destination}."
        view?.findViewById<TextView>(R.id.btnChangeExpenseTrip)?.text =
            "${trip.tripName} · Change trip"
        totalSpent.text = formatCurrency(spent)
        budgetLine.text = "of ${formatCurrency(trip.budget)} budget · MYR"
        remaining.text = "${formatCurrency(remainingAmount)} remaining"
        budgetProgress.max = 1000
        budgetProgress.progress = if (trip.budget > 0.0) {
            ((spent / trip.budget).coerceIn(0.0, 1.0) * 1000).toInt()
        } else 0

        val totals = categories.associateWith { category ->
            expenses.filter { it.category == category }.sumOf { it.amount }
        }
        renderCategoryRows(totals)
        renderRecentExpenses(expenses)
    }

    private fun renderCategoryRows(totals: Map<String, Double>) {
        categoryRows.removeAllViews()
        categories.forEachIndexed { index, category ->
            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(0, dp(7), 0, dp(7))
            }

            val label = TextView(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = category
                textSize = 13f
                setTextColor(0xFF223838.toInt())
            }
            val value = TextView(requireContext()).apply {
                text = formatCurrency(totals[category] ?: 0.0)
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(0xFF245B55.toInt())
            }
            row.addView(label)
            row.addView(value)
            categoryRows.addView(row)

            if (index != categories.lastIndex) {
                val divider = View(requireContext()).apply {
                    setBackgroundColor(0xFFEDE7F2.toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(1)
                    )
                }
                categoryRows.addView(divider)
            }
        }
    }

    private fun renderRecentExpenses(expenses: List<ExpenseRecord>) {
        recentExpenses.removeAllViews()
        emptyExpenses.visibility = if (expenses.isEmpty()) View.VISIBLE else View.GONE

        expenses.take(5).forEach { expense ->
            val card = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                setBackgroundResource(R.drawable.bg_tripmate_surface)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
            }

            val name = TextView(requireContext()).apply {
                text = expense.expenseName
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(0xFF223838.toInt())
            }
            val detail = TextView(requireContext()).apply {
                text = "${expense.category} · ${formatDate(expense.expenseDate)}"
                textSize = 12f
                setTextColor(0xFF626975.toInt())
                setPadding(0, dp(4), 0, 0)
            }
            val amount = TextView(requireContext()).apply {
                text = formatCurrency(expense.amount)
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(0xFF245B55.toInt())
                setPadding(0, dp(7), 0, 0)
            }

            card.addView(name)
            card.addView(detail)
            card.addView(amount)
            recentExpenses.addView(card)
        }
    }

    private fun showTripPicker() {
        if (availableTrips.isEmpty()) return
        val labels = availableTrips.map { "${it.tripName} · ${it.destination}" }.toTypedArray()
        AlertDialog.Builder(requireContext())
            .setTitle("Choose a trip")
            .setItems(labels) { _, index ->
                selectedTripId = availableTrips[index].id
                loadTripsAndExpenses()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun formatCurrency(value: Double): String =
        NumberFormat.getCurrencyInstance(Locale("en", "MY")).format(value)

    private fun formatDate(value: String): String {
        return try {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(value)
            if (parsed == null) value else SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(parsed)
        } catch (_: Exception) {
            value
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val ARG_TRIP_ID = "trip_id"

        fun newInstance(tripId: String? = null): ExpensesFragment {
            return ExpensesFragment().apply {
                arguments = Bundle().apply {
                    if (!tripId.isNullOrBlank()) putString(ARG_TRIP_ID, tripId)
                }
            }
        }
    }
}

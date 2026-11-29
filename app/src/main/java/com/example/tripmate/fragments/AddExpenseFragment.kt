package com.example.tripmate.fragments

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.tripmate.MainActivity
import com.example.tripmate.R
import com.example.tripmate.data.ExpenseRepository
import com.example.tripmate.data.TripRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class AddExpenseFragment : Fragment(R.layout.fragment_add_expense) {

    private val tripRepository = TripRepository()
    private val expenseRepository = ExpenseRepository()

    private var selectedCategory = "Food & Drinks"
    private var selectedDate = LocalDate.now()

    private val categories = arrayOf(
        "Food & Drinks",
        "Transport",
        "Stay & Activities",
        "Other"
    )

    private val displayDateFormatter =
        DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault())

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val tripId = arguments?.getString(ARG_TRIP_ID)
        if (tripId.isNullOrBlank()) {
            (activity as? MainActivity)?.openExpenses()
            return
        }

        view.findViewById<View>(R.id.btnBackAddExpense).setOnClickListener {
            (activity as? MainActivity)?.openExpenses(tripId)
        }
        view.findViewById<View>(R.id.btnCancelExpense).setOnClickListener {
            (activity as? MainActivity)?.openExpenses(tripId)
        }
        view.findViewById<View>(R.id.btnExpenseCategory).setOnClickListener {
            showCategoryPicker(view)
        }
        view.findViewById<View>(R.id.btnExpenseDate).setOnClickListener {
            showDatePicker(view)
        }
        view.findViewById<View>(R.id.btnSaveExpense).setOnClickListener {
            saveExpense(view, tripId)
        }

        view.findViewById<TextView>(R.id.btnExpenseDate).text =
            selectedDate.format(displayDateFormatter)
        view.findViewById<TextView>(R.id.btnExpenseCategory).text = selectedCategory

        loadTrip(view, tripId)
    }

    private fun loadTrip(view: View, tripId: String) {
        val progress = view.findViewById<View>(R.id.progressAddExpense)
        val form = view.findViewById<View>(R.id.addExpenseForm)
        val actions = view.findViewById<View>(R.id.addExpenseActions)

        progress.visibility = View.VISIBLE
        form.visibility = View.GONE
        actions.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val loadedTrip = withContext(Dispatchers.IO) {
                    tripRepository.getTripById(tripId)
                }
                val expenses = withContext(Dispatchers.IO) {
                    expenseRepository.getExpensesForTrip(tripId)
                }
                if (!isAdded) return@launch

                val spent = expenses.sumOf { it.amount }
                val remaining = loadedTrip.budget - spent
                view.findViewById<TextView>(R.id.tvAddExpenseTripName).text =
                    loadedTrip.tripName
                view.findViewById<TextView>(R.id.tvAddExpenseRemaining).text =
                    "Remaining budget · ${formatCurrency(remaining)}"

                form.visibility = View.VISIBLE
                actions.visibility = View.VISIBLE
            } catch (exception: Exception) {
                if (isAdded) {
                    Toast.makeText(
                        requireContext(),
                        exception.message ?: "Unable to load this trip.",
                        Toast.LENGTH_LONG
                    ).show()
                    // Keep the original trip selected when returning to Expenses.
                    (activity as? MainActivity)?.openExpenses(tripId)
                }
            } finally {
                if (isAdded) {
                    progress.visibility = View.GONE
                }
            }
        }
    }

    private fun showCategoryPicker(view: View) {
        val selectedIndex = categories.indexOf(selectedCategory).coerceAtLeast(0)
        AlertDialog.Builder(requireContext())
            .setTitle("Choose expense category")
            .setSingleChoiceItems(categories, selectedIndex) { dialog, which ->
                selectedCategory = categories[which]
                view.findViewById<TextView>(R.id.btnExpenseCategory).text = selectedCategory
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDatePicker(view: View) {
        DatePickerDialog(
            requireContext(),
            { _, year, month, day ->
                selectedDate = LocalDate.of(year, month + 1, day)
                view.findViewById<TextView>(R.id.btnExpenseDate).text =
                    selectedDate.format(displayDateFormatter)
            },
            selectedDate.year,
            selectedDate.monthValue - 1,
            selectedDate.dayOfMonth
        ).show()
    }

    private fun saveExpense(view: View, tripId: String) {
        val nameField = view.findViewById<EditText>(R.id.etExpenseName)
        val amountField = view.findViewById<EditText>(R.id.etExpenseAmount)
        val notesField = view.findViewById<EditText>(R.id.etExpenseNotes)

        val name = nameField.text.toString().trim()
        val amount = amountField.text.toString().trim().toDoubleOrNull()
        if (name.isBlank()) {
            nameField.error = "Enter an expense name."
            nameField.requestFocus()
            return
        }
        if (amount == null || !amount.isFinite() || amount <= 0.0) {
            amountField.error = "Enter an amount greater than zero."
            amountField.requestFocus()
            return
        }

        val saveButton = view.findViewById<TextView>(R.id.btnSaveExpense)
        saveButton.isEnabled = false
        saveButton.text = "Saving…"

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    expenseRepository.addExpense(
                        tripId = tripId,
                        expenseName = name,
                        amount = amount,
                        category = selectedCategory,
                        expenseDate = selectedDate.toString(),
                        notes = notesField.text.toString()
                    )
                }
                if (isAdded) {
                    Toast.makeText(
                        requireContext(),
                        "Expense saved.",
                        Toast.LENGTH_SHORT
                    ).show()
                    (activity as? MainActivity)?.openExpenses(tripId)
                }
            } catch (exception: Exception) {
                if (isAdded) {
                    Toast.makeText(
                        requireContext(),
                        exception.message ?: "Unable to save the expense.",
                        Toast.LENGTH_LONG
                    ).show()
                    saveButton.isEnabled = true
                    saveButton.text = "Save Expense"
                }
            }
        }
    }

    private fun formatCurrency(amount: Double): String =
        NumberFormat.getCurrencyInstance(Locale("en", "MY")).format(amount)

    companion object {
        private const val ARG_TRIP_ID = "trip_id"

        fun newInstance(tripId: String): AddExpenseFragment {
            return AddExpenseFragment().apply {
                arguments = Bundle().apply { putString(ARG_TRIP_ID, tripId) }
            }
        }
    }
}

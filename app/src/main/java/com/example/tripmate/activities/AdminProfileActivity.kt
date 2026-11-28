package com.example.tripmate.activities

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.tripmate.R
import com.example.tripmate.data.AuthenticationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AdminProfileActivity : AppCompatActivity() {

    private val authRepository = AuthenticationRepository()

    private val activityScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private lateinit var profileContent: View
    private lateinit var progressVerifyAdmin: ProgressBar

    private lateinit var tvAdminProfileName: TextView
    private lateinit var tvAdminProfileEmail: TextView
    private lateinit var tvAdminProfileRole: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        setContentView(R.layout.activity_admin_profile)

        ViewCompat.setOnApplyWindowInsetsListener(
            findViewById(R.id.adminProfileRoot)
        ) { view, insets ->

            val systemBars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars()
            )

            view.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                systemBars.bottom
            )

            insets
        }

        bindViews()
        setupNavigation()
        setupButtons()
        verifyAdministrator()
    }

    private fun bindViews() {
        profileContent = findViewById(R.id.adminProfileContent)
        progressVerifyAdmin =
            findViewById(R.id.progressVerifyAdminProfile)

        tvAdminProfileName =
            findViewById(R.id.tvAdminProfileName)

        tvAdminProfileEmail =
            findViewById(R.id.tvAdminProfileEmail)

        tvAdminProfileRole =
            findViewById(R.id.tvAdminProfileRole)
    }

    private fun setupNavigation() {
        findViewById<View>(R.id.btnAdminProfileBack)
            .setOnClickListener {
                finish()
            }

        findViewById<LinearLayout>(
            R.id.navAdminProfileDashboard
        ).setOnClickListener {
            openDashboard()
        }

        findViewById<LinearLayout>(
            R.id.navAdminProfileDestinations
        ).setOnClickListener {
            openManageDestinations()
        }

        findViewById<LinearLayout>(
            R.id.navAdminProfileAccount
        ).setOnClickListener {
            // Already on the Admin Profile screen.
        }
    }

    private fun setupButtons() {
        findViewById<Button>(
            R.id.btnProfileManageDestinations
        ).setOnClickListener {
            openManageDestinations()
        }

        findViewById<Button>(
            R.id.btnProfileLogout
        ).setOnClickListener {
            signOut()
        }
    }

    private fun verifyAdministrator() {
        activityScope.launch {
            try {
                val profile =
                    authRepository.getCurrentProfile()

                if (profile?.role != "admin") {
                    Toast.makeText(
                        this@AdminProfileActivity,
                        R.string.admin_access_required,
                        Toast.LENGTH_LONG
                    ).show()

                    openLogin()
                    return@launch
                }

                val fullName = profile.fullName
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: getString(R.string.admin_fallback_name)

                val email =
                    authRepository.getCurrentUserEmail()
                        ?.takeIf { it.isNotBlank() }
                        ?: getString(
                            R.string.admin_email_unavailable
                        )

                tvAdminProfileName.text = fullName
                tvAdminProfileEmail.text = email
                tvAdminProfileRole.text =
                    getString(R.string.admin_role_label)

                progressVerifyAdmin.visibility = View.GONE
                profileContent.visibility = View.VISIBLE

            } catch (e: Exception) {
                Toast.makeText(
                    this@AdminProfileActivity,
                    e.message
                        ?: getString(
                            R.string.admin_verification_failed
                        ),
                    Toast.LENGTH_LONG
                ).show()

                openLogin()
            }
        }
    }

    private fun openDashboard() {
        val intent = Intent(
            this,
            AdminDashboardActivity::class.java
        ).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        startActivity(intent)
        finish()
    }

    private fun openManageDestinations() {
        val intent = Intent(
            this,
            ManageDestinationsActivity::class.java
        )

        startActivity(intent)
        finish()
    }

    private fun signOut() {
        activityScope.launch {
            try {
                authRepository.signOut()
                openLogin()
            } catch (e: Exception) {
                Toast.makeText(
                    this@AdminProfileActivity,
                    e.message
                        ?: getString(
                            R.string.admin_sign_out_failed
                        ),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun openLogin() {
        val intent = Intent(
            this,
            LoginActivity::class.java
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK
        }

        startActivity(intent)
        finish()
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }
}

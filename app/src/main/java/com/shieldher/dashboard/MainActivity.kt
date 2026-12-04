package com.shieldher.dashboard

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.shieldher.R
import com.shieldher.dashboard.common.AppSettings
import com.shieldher.dashboard.common.DebugRegistry
import com.shieldher.dashboard.common.DemoState
import com.shieldher.dashboard.common.applyTo
import com.shieldher.dashboard.data.ServiceLocator
import com.shieldher.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var appSettings: AppSettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ServiceLocator.init(applicationContext)

        // Screen protection (FLAG_SECURE) applied before setContentView
        appSettings = AppSettings(this)
        applyTo(window, appSettings)

        // Edge-to-edge: let the app draw behind system bars
        WindowCompat.setDecorFitsSystemWindows(window, false)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Apply system-bar insets: top inset → status_bar_spacer height, left/right → root padding
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // Status bar spacer: exact height of top system bar
            binding.statusBarSpacer.layoutParams =
                binding.statusBarSpacer.layoutParams.also { lp ->
                    (lp as ViewGroup.LayoutParams).height = systemBars.top
                }
            // Left / right padding only on the root (bottom handled by BottomNavigationView)
            binding.root.setPadding(systemBars.left, 0, systemBars.right, 0)
            insets
        }

        // Connect bottom navigation to NavController
        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host) as NavHostFragment
        val navController = navHostFragment.navController
        binding.bottomNav.setupWithNavController(navController)

        // First run navigation to onboarding
        if (savedInstanceState == null && !appSettings.onboardingSeen) {
            navController.navigate(R.id.onboardingFragment)
        }

        // Observe demo mode state to update banner and FLAG_SECURE immediately
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                DemoState.flow.collect { active ->
                    val bannerText = DebugRegistry.demoBannerText
                    if (active && !bannerText.isNullOrBlank()) {
                        binding.demoBanner.text = bannerText
                        binding.demoBanner.visibility = View.VISIBLE
                    } else {
                        binding.demoBanner.visibility = View.GONE
                    }
                    applyTo(window, appSettings)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Re-apply in case settings changed while paused
        applyTo(window, appSettings)
    }
}

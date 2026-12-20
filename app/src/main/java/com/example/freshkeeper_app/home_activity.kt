package com.example.freshkeeper_app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import com.google.android.material.bottomnavigation.BottomNavigationView

class home_activity : AppCompatActivity() {

    private var currentIndex = 0

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppSettings.applySavedTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        window.statusBarColor = getColor(R.color.green_dark)

        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavigationView)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.homeRoot)) { _, insets ->
            val navBar = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            bottomNav.setPadding(0, 0, 0, navBar.bottom)
            insets
        }

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.frame_container, home_fragment())
                .commit()
            currentIndex = 0
        }

        solicitarPermisoNotificacionesSiFalta()

        bottomNav.setOnItemSelectedListener { item ->
            var newIndex = currentIndex
            var newFragment: Fragment = home_fragment()

            when (item.itemId) {
                R.id.navigation_home -> {
                    newIndex = 0
                    newFragment = home_fragment()
                }
                R.id.navigation_add -> {
                    newIndex = 1
                    newFragment = productos_fragment()
                }
                R.id.navigation_user -> {
                    newIndex = 2
                    newFragment = usuario_fragment()
                }
            }

            if (newIndex == currentIndex && supportFragmentManager.backStackEntryCount == 0) {
                return@setOnItemSelectedListener false
            }

            supportFragmentManager.popBackStack(
                null,
                androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE
            )

            val transaction = supportFragmentManager.beginTransaction()
            if (newIndex > currentIndex) {
                transaction.setCustomAnimations(R.anim.slide_in_right, R.anim.slide_out_left)
            } else if (newIndex < currentIndex) {
                transaction.setCustomAnimations(R.anim.slide_in_left, R.anim.slide_out_right)
            } else {
                transaction.setCustomAnimations(R.anim.fade_in, R.anim.fade_out)
            }

            transaction.replace(R.id.frame_container, newFragment).commit()
            currentIndex = newIndex
            true
        }
    }

    private fun solicitarPermisoNotificacionesSiFalta() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            AppSettings.areNotificationsEnabled(this) &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

package com.example.freshkeeper_app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth

class SplashActivity : AppCompatActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var navigated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        AppSettings.applySavedTheme(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContentView(R.layout.activity_splash)

        val root = findViewById<View>(R.id.splashRoot)
        val logoContainer = findViewById<View>(R.id.splashLogoContainer)

        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        // Entrada suave del logo grande + nombre
        logoContainer.alpha = 0f
        logoContainer.scaleX = 0.85f
        logoContainer.scaleY = 0.85f
        logoContainer.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(520L)
            .setInterpolator(OvershootInterpolator(1.05f))
            .start()

        // Se desvanece desplazándose de derecha a izquierda
        handler.postDelayed({
            if (isFinishing || isDestroyed || navigated) return@postDelayed
            val screenWidth = (root.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels).toFloat()
            logoContainer.animate()
                .translationX(-screenWidth * 0.45f)
                .alpha(0f)
                .setDuration(550L)
                .setInterpolator(AccelerateDecelerateInterpolator())
                .withEndAction {
                    irASiguientePantalla()
                }
                .start()
        }, 1450L)
    }

    private fun irASiguientePantalla() {
        if (navigated || isFinishing) return
        navigated = true

        val prefs = getSharedPreferences("freshkeeper_prefs", MODE_PRIVATE)
        val seenIntro = prefs.getBoolean("seen_app_purpose", false)
        val loggedIn = FirebaseAuth.getInstance().currentUser != null

        val nextIntent = when {
            !seenIntro -> Intent(this, OnboardingActivity::class.java)
            loggedIn -> Intent(this, home_activity::class.java)
            else -> Intent(this, MainActivity::class.java)
        }

        startActivity(nextIntent)
        overridePendingTransition(R.anim.fade_in, R.anim.fade_out)
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
    }
}

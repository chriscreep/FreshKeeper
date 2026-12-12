package com.example.freshkeeper_app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
import com.google.firebase.auth.FirebaseAuth

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        AppSettings.applySavedTheme(this)
        super.onCreate(savedInstanceState)

        if (FirebaseAuth.getInstance().currentUser != null) {
            startActivity(Intent(this, home_activity::class.java))
            finish()
            return
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContentView(R.layout.activity_main)

        val scrollMain = findViewById<NestedScrollView>(R.id.scrollMain)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            scrollMain.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val btnIniciarSesion = findViewById<ConstraintLayout>(R.id.constraintLayout)
        btnIniciarSesion.setOnClickListener {
            startActivity(Intent(this, login_activity::class.java))
            overridePendingTransition(R.anim.slide_in_right, R.anim.fade_out)
        }

        val btnRegistrarse = findViewById<ConstraintLayout>(R.id.btn_registrarse)
        btnRegistrarse.setOnClickListener {
            startActivity(Intent(this, registrar_activity::class.java))
            overridePendingTransition(R.anim.slide_in_right, R.anim.fade_out)
        }
    }
}

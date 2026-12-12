package com.example.freshkeeper_app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import com.google.firebase.auth.FirebaseAuth

data class OnboardingSlide(
    val tag: String,
    val title: String,
    val description: String,
    val imageRes: Int,
    val centerFit: Boolean = false
)

class OnboardingActivity : AppCompatActivity() {

    private lateinit var viewPager: ViewPager2
    private lateinit var btnSiguiente: Button

    private val slides = listOf(
        OnboardingSlide(
            tag = "1 • Organiza tu despensa",
            title = "Todos tus alimentos en un solo lugar",
            description = "FreshKeeper te ayuda a registrar cada alimento con su categoría y fecha de vencimiento, o escanear su código de barras al instante.",
            imageRes = R.drawable.canasta,
            centerFit = true
        ),
        OnboardingSlide(
            tag = "2 • Alertas inteligentes",
            title = "Recibe avisos antes de que venzan",
            description = "Visualiza qué productos vencen esta semana y recibe notificaciones a tiempo para aprovecharlos antes de que se echen a perder.",
            imageRes = R.drawable.bg_food2
        ),
        OnboardingSlide(
            tag = "3 • Cero desperdicio",
            title = "Ahorra dinero y come más fresco",
            description = "Consulta consejos diarios de conservación y mantén tu cocina organizada para reducir el desperdicio de comida.",
            imageRes = R.drawable.bg_food4
        )
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContentView(R.layout.activity_onboarding)

        val root = findViewById<View>(R.id.onboardingRoot)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        viewPager = findViewById(R.id.vpOnboarding)
        btnSiguiente = findViewById(R.id.btnSiguienteOnboarding)
        val tabLayout = findViewById<TabLayout>(R.id.tlOnboarding)
        val tvSaltar = findViewById<TextView>(R.id.tvSaltarOnboarding)

        viewPager.adapter = OnboardingAdapter(slides)
        TabLayoutMediator(tabLayout, viewPager) { _, _ -> }.attach()

        viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                if (position == slides.lastIndex) {
                    btnSiguiente.text = "¡Comenzar!"
                    tvSaltar.visibility = View.INVISIBLE
                } else {
                    btnSiguiente.text = "Siguiente"
                    tvSaltar.visibility = View.VISIBLE
                }
            }
        })

        btnSiguiente.setOnClickListener {
            if (viewPager.currentItem < slides.lastIndex) {
                viewPager.currentItem += 1
            } else {
                finalizarOnboarding()
            }
        }

        tvSaltar.setOnClickListener {
            finalizarOnboarding()
        }
    }

    private fun finalizarOnboarding() {
        getSharedPreferences("freshkeeper_prefs", MODE_PRIVATE)
            .edit()
            .putBoolean("seen_app_purpose", true)
            .apply()

        val nextIntent = if (FirebaseAuth.getInstance().currentUser != null) {
            Intent(this, home_activity::class.java)
        } else {
            Intent(this, MainActivity::class.java)
        }

        startActivity(nextIntent)
        overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left)
        finish()
    }
}

private class OnboardingAdapter(
    private val items: List<OnboardingSlide>
) : RecyclerView.Adapter<OnboardingAdapter.SlideViewHolder>() {

    class SlideViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivImage: ImageView = view.findViewById(R.id.ivSlideImage)
        val tvTag: TextView = view.findViewById(R.id.tvSlideTag)
        val tvTitle: TextView = view.findViewById(R.id.tvSlideTitle)
        val tvDesc: TextView = view.findViewById(R.id.tvSlideDesc)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SlideViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_onboarding_slide, parent, false)
        return SlideViewHolder(view)
    }

    override fun onBindViewHolder(holder: SlideViewHolder, position: Int) {
        val slide = items[position]
        holder.ivImage.setImageResource(slide.imageRes)
        if (slide.centerFit) {
            holder.ivImage.scaleType = ImageView.ScaleType.FIT_CENTER
            val pad = (24 * holder.itemView.resources.displayMetrics.density).toInt()
            holder.ivImage.setPadding(pad, pad, pad, pad)
        } else {
            holder.ivImage.scaleType = ImageView.ScaleType.CENTER_CROP
            holder.ivImage.setPadding(0, 0, 0, 0)
        }
        holder.tvTag.text = slide.tag
        holder.tvTitle.text = slide.title
        holder.tvDesc.text = slide.description
    }

    override fun getItemCount(): Int = items.size
}

package id.ac.polbeng.erikaardini.photogoapp

import android.os.Bundle
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.button.MaterialButton
import java.text.NumberFormat
import java.util.Locale

class AgendaDetailActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_agenda_detail)

        val btnBack = findViewById<ImageButton>(R.id.btnBackAgendaDetail)
        val tvStatusBadge = findViewById<TextView>(R.id.tvAgendaStatusBadge)
        val tvClientName = findViewById<TextView>(R.id.tvDetailClientName)
        val tvPackageName = findViewById<TextView>(R.id.tvDetailPackageName)
        val tvSchedule = findViewById<TextView>(R.id.tvDetailSchedule)
        val tvLocation = findViewById<TextView>(R.id.tvDetailLocation)
        val tvNotes = findViewById<TextView>(R.id.tvDetailNotes)
        val tvNetIncome = findViewById<TextView>(R.id.tvDetailNetIncome)
        val btnStartSession = findViewById<MaterialButton>(R.id.btnStartSession)

        val clientName = intent.getStringExtra("EXTRA_CLIENT_NAME") ?: "Klien"
        val packageName = intent.getStringExtra("EXTRA_PACKAGE_NAME") ?: "Sesi Pemotretan"
        val date = intent.getStringExtra("EXTRA_BOOKING_DATE") ?: "-"
        val time = intent.getStringExtra("EXTRA_EVENT_TIME") ?: "-"
        val location = intent.getStringExtra("EXTRA_LOCATION") ?: "-"
        val notes = intent.getStringExtra("EXTRA_NOTES") ?: "Tidak ada catatan khusus"
        val totalPrice = intent.getDoubleExtra("EXTRA_TOTAL_PRICE", 0.0)
        val status = intent.getStringExtra("EXTRA_STATUS") ?: "confirmed"

        val formatter = NumberFormat.getCurrencyInstance(Locale("id", "ID")).apply {
            maximumFractionDigits = 0
        }

        tvStatusBadge.text = if (status.equals("confirmed", ignoreCase = true)) {
            "• Terkonfirmasi"
        } else {
            status
        }
        tvClientName.text = clientName
        tvPackageName.text = packageName
        tvSchedule.text = "$date • $time"
        tvLocation.text = location
        tvNotes.text = notes
        tvNetIncome.text = formatter.format(totalPrice)

        btnBack.setOnClickListener {
            finish()
        }

        btnStartSession.setOnClickListener {
            Toast.makeText(
                this,
                "Sesi pemotretan bersama $clientName dimulai",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
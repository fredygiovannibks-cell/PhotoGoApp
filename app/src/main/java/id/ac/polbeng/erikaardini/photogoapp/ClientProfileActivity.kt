package id.ac.polbeng.erikaardini.photogoapp

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView

class ClientProfileActivity : AppCompatActivity() {

    private var clientName: String = "Amanda Syafitri"
    private var clientEmail: String = "amanda.client@photogo.app"
    private var clientPhone: String = "0812-3456-7890"
    private var clientUserId: Int = -1

    private lateinit var tvProfileAvatarInitial: TextView
    private lateinit var tvProfileName: TextView
    private lateinit var tvProfileEmail: TextView
    private lateinit var tvProfilePhone: TextView

    private lateinit var menuOrders: LinearLayout
    private lateinit var menuSavedPhotographers: LinearLayout
    private lateinit var menuPromo: LinearLayout
    private lateinit var menuPaymentMethods: LinearLayout
    private lateinit var menuSupportGuarantee: LinearLayout
    private lateinit var cardRegisterPro: MaterialCardView
    private lateinit var btnLogout: MaterialButton
    private lateinit var bottomNavClient: BottomNavigationView

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_client_profile)

        bindViews()
        loadSessionInfo()
        setupBottomNav()
        setupMenuActions()
    }

    override fun onResume() {
        super.onResume()
        loadSessionInfo()
        bottomNavClient.selectedItemId = R.id.nav_client_profile
        animateBottomNavItem(R.id.nav_client_profile)
    }

    private fun bindViews() {
        tvProfileAvatarInitial = findViewById(R.id.tvProfileAvatarInitial)
        tvProfileName = findViewById(R.id.tvProfileName)
        tvProfileEmail = findViewById(R.id.tvProfileEmail)
        tvProfilePhone = findViewById(R.id.tvProfilePhone)

        menuOrders = findViewById(R.id.menuOrders)
        menuSavedPhotographers = findViewById(R.id.menuSavedPhotographers)
        menuPromo = findViewById(R.id.menuPromo)
        menuPaymentMethods = findViewById(R.id.menuPaymentMethods)
        menuSupportGuarantee = findViewById(R.id.menuSupportGuarantee)
        cardRegisterPro = findViewById(R.id.cardRegisterPro)
        btnLogout = findViewById(R.id.btnLogout)
        bottomNavClient = findViewById(R.id.bottomNavClient)
    }

    private fun loadSessionInfo() {
        val prefs = getSharedPreferences("photogo_prefs", MODE_PRIVATE)

        val intentName = intent.getStringExtra("EXTRA_USER_NAME")
            ?: intent.getStringExtra("user_name")
            ?: intent.getStringExtra("name")
        val intentEmail = intent.getStringExtra("EXTRA_USER_EMAIL")
            ?: intent.getStringExtra("user_email")
            ?: intent.getStringExtra("email")
        val intentPhone = intent.getStringExtra("EXTRA_USER_PHONE")
            ?: intent.getStringExtra("user_phone")
            ?: intent.getStringExtra("phone")

        if (!intentName.isNullOrBlank()) {
            prefs.edit().putString("user_name", intentName.trim()).apply()
            clientName = intentName.trim()
        } else {
            val savedName = prefs.getString("user_name", null)
                ?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("Fotografer", ignoreCase = true) }
            clientName = savedName ?: "Amanda Syafitri"
        }

        if (!intentEmail.isNullOrBlank()) {
            prefs.edit().putString("user_email", intentEmail.trim()).apply()
            clientEmail = intentEmail.trim()
        } else {
            clientEmail = prefs.getString("user_email", "amanda.client@photogo.app") ?: "amanda.client@photogo.app"
        }

        if (!intentPhone.isNullOrBlank()) {
            prefs.edit().putString("user_phone", intentPhone.trim()).apply()
            clientPhone = intentPhone.trim()
        } else {
            clientPhone = prefs.getString("user_phone", "0812-3456-7890") ?: "0812-3456-7890"
        }

        clientUserId = prefs.getInt("user_id", -1)

        tvProfileName.text = clientName
        tvProfileEmail.text = clientEmail
        tvProfilePhone.text = clientPhone
        tvProfileAvatarInitial.text = clientName.firstOrNull()?.uppercaseChar()?.toString() ?: "A"
    }

    private fun setupBottomNav() {
        bottomNavClient.selectedItemId = R.id.nav_client_profile
        bottomNavClient.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_client_home -> {
                    startActivity(Intent(this, ClientHomeActivity::class.java))
                    overridePendingTransition(0, 0)
                    finish()
                    true
                }
                R.id.nav_client_orders -> {
                    startActivity(Intent(this, ClientOrdersActivity::class.java))
                    overridePendingTransition(0, 0)
                    finish()
                    true
                }
                R.id.nav_client_profile -> true
                else -> false
            }
        }
    }

    private fun animateBottomNavItem(itemId: Int) {
        val itemView = bottomNavClient.findViewById<View>(itemId) ?: return
        itemView.animate()
            .scaleX(1.1f)
            .scaleY(1.1f)
            .setDuration(120)
            .withEndAction {
                itemView.animate()
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .setDuration(100)
                    .start()
            }
            .start()
    }

    private fun setupMenuActions() {
        menuOrders.setOnClickListener {
            startActivity(Intent(this, ClientOrdersActivity::class.java))
        }

        menuSavedPhotographers.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("⭐ Fotografer Tersimpan")
                .setMessage("1. Rian Ardiansyah (Wisuda & Portrait)\n2. Sarah Wijaya (Wedding & Pre-wedding)\n3. Dimas Kurnia (Food & Product)\n\nFotografer ini dapat langsung Anda pesan kapan saja.")
                .setPositiveButton("Tutup", null)
                .show()
        }

        menuPromo.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("🏷️ Promo & Voucher Aktif")
                .setMessage("• WISUDAGO — Diskon 20% Booking Wisuda\n• PHOTOGO10 — Diskon 10% Pengguna Baru\n• FREESERVICE — Bebas Biaya Layanan Aplikasi\n\nGunakan kode voucher ini pada halaman checkout pemesanan.")
                .setPositiveButton("Tutup", null)
                .show()
        }

        menuPaymentMethods.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("💳 Metode Pembayaran Terhubung")
                .setMessage("• QRIS Instant (BCA, GoPay, OVO, ShopeePay, DANA)\n• Virtual Account (BCA, Mandiri, BRI, BNI)\n• E-Wallet Direct Link (GoPay, ShopeePay)\n\nSemua transaksi dilindungi oleh sistem Rekening Bersama PhotoGo.")
                .setPositiveButton("Tutup", null)
                .show()
        }

        menuSupportGuarantee.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("🛡️ Pusat Bantuan & Garansi PhotoGo")
                .setMessage("• Garansi Cuaca: Bebas reschedule jadwal foto tanpa biaya jika cuaca hujan.\n• Rekening Bersama: Dana ditahan hingga hasil foto HD selesai dikirim.\n• Layanan Pelanggan 24/7: Hubungi cs@photogo.app atau WhatsApp +62 812-3456-7890.")
                .setPositiveButton("Tutup", null)
                .show()
        }

        cardRegisterPro.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("📷 Daftar Fotografer PRO")
                .setMessage("Apakah Anda ingin mendaftar sebagai Mitra Fotografer PRO di PhotoGo untuk mulai menerima pesanan foto?")
                .setPositiveButton("Daftar Sekarang") { _, _ ->
                    val intent = Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    startActivity(intent)
                    finish()
                }
                .setNegativeButton("Batal", null)
                .show()
        }

        btnLogout.setOnClickListener {
            showLogoutConfirmationDialog()
        }
    }

    private fun showLogoutConfirmationDialog() {
        AlertDialog.Builder(this)
            .setTitle("Konfirmasi Keluar")
            .setMessage("Apakah Anda yakin ingin keluar dari akun $clientName?")
            .setPositiveButton("Ya, Keluar") { _, _ ->
                val prefs = getSharedPreferences("photogo_prefs", MODE_PRIVATE)
                prefs.edit().clear().apply()

                Toast.makeText(this, "Berhasil keluar dari akun.", Toast.LENGTH_SHORT).show()

                val intent = Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                startActivity(intent)
                finish()
            }
            .setNegativeButton("Batal", null)
            .show()
    }
}

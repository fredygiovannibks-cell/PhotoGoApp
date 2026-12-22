package id.ac.polbeng.erikaardini.photogoapp

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.CalendarView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.Executors

class BookingCheckoutActivity : AppCompatActivity() {

    companion object {
        private const val LOCATION_PERMISSION_REQ_CODE = 1001
    }

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val selectedCalendar: Calendar = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, 1) // Default besok
    }

    // Intent Extra Data
    private var photographerId: Int = -1
    private var photographerName: String = "Fotografer"
    private var photographerCity: String = "Bengkalis"
    private var photographerRating: Double = 4.9
    private var photographerReviewCount: Int = 120
    private var pricePerHour: Long = 350000L
    private var packageId: Int = 1
    private var packageName: String? = null
    private var packagePrice: Long = -1L
    private var packageDuration: String? = null
    private var avatarUrl: String? = null

    // Session Data
    private var clientUserId: Int = -1
    private var clientName: String = "Amanda"

    // GPS & Map Data
    private var currentLat: Double = -1.464
    private var currentLng: Double = 102.107
    private var selectedIsoDate: String = ""

    // Selection States
    private var selectedTimeSlot = "13:00 - 15:00"
    private var selectedPaymentMethod = "QRIS Instant"

    // Cost Breakdown
    private val appFee = 15000L
    private val promoDiscount = 50000L
    private var currentBaseFee = 700000L
    private var currentTotal = 665000L

    // UI References
    private lateinit var tvCheckoutClientAvatar: TextView
    private lateinit var ivPhotographerAvatar: ImageView
    private lateinit var tvAvatarInitial: TextView
    private lateinit var tvPhotographerName: TextView
    private lateinit var tvVerifiedBadge: TextView
    private lateinit var tvRatingBadge: TextView
    private lateinit var tvSessionCount: TextView
    private lateinit var tvCity: TextView
    private lateinit var tvPackageName: TextView
    private lateinit var tvPackagePrice: TextView
    private lateinit var tvPackageDuration: TextView

    private lateinit var tvMonthYear: TextView
    private lateinit var calendarViewCheckout: CalendarView
    private lateinit var tvSelectedDateLabel: TextView

    private lateinit var cardSlotPagi: MaterialCardView
    private lateinit var cardSlotSiang: MaterialCardView
    private lateinit var cardSlotSunset: MaterialCardView
    private lateinit var tvSlotPagiTime: TextView
    private lateinit var tvSlotPagiLabel: TextView
    private lateinit var tvSlotSiangTime: TextView
    private lateinit var tvSlotSiangLabel: TextView
    private lateinit var tvSlotSunsetTime: TextView
    private lateinit var tvSlotSunsetLabel: TextView

    private lateinit var webViewMap: WebView
    private lateinit var btnOpenExternalMap: MaterialButton
    private lateinit var btnCheckoutGps: TextView
    private lateinit var pbLocationLoading: ProgressBar
    private lateinit var etLocation: TextInputEditText
    private lateinit var etNotes: TextInputEditText

    private lateinit var tvBaseFeeLabel: TextView
    private lateinit var tvBaseFeeValue: TextView
    private lateinit var tvAppFeeValue: TextView
    private lateinit var tvPromoValue: TextView
    private lateinit var tvTotalPriceDetail: TextView
    private lateinit var tvTotalPriceBottom: TextView

    private lateinit var cardPayQris: MaterialCardView
    private lateinit var cardPayVa: MaterialCardView
    private lateinit var cardPayEwallet: MaterialCardView
    private lateinit var rbQris: RadioButton
    private lateinit var rbVa: RadioButton
    private lateinit var rbEwallet: RadioButton

    private lateinit var btnConfirmAndPay: MaterialButton
    private lateinit var pbLoadingCheckout: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_booking_checkout)

        parseIntentExtras()
        loadSessionInfo()
        bindViews()
        setupInlineCalendar()
        setupInteractiveMap()
        populatePhotographerData()
        setupInteractions()
        calculateTotal()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fetchDeviceGpsLocation()
        }
    }

    private fun parseIntentExtras() {
        photographerId = intent.getIntExtra("id_profile", -1)
        photographerName = intent.getStringExtra("name").orEmpty().ifEmpty { "Rian Ardiansyah" }
        photographerCity = intent.getStringExtra("city").orEmpty().ifEmpty { "Bengkalis" }
        photographerRating = intent.getDoubleExtra("rating", 4.9)
        if (photographerRating <= 0.0) photographerRating = 4.9
        photographerReviewCount = intent.getIntExtra("review_count", 120)
        if (photographerReviewCount <= 0) photographerReviewCount = 120
        pricePerHour = intent.getLongExtra("price_per_hour", 350000L)
        if (pricePerHour <= 0L) pricePerHour = 350000L

        val hasExplicitPackageId = intent.hasExtra("id_package") || intent.hasExtra("package_id")
        packageId = intent.getIntExtra("id_package", intent.getIntExtra("package_id", 1))
        if (!hasExplicitPackageId && photographerId == 3) {
            packageId = 2
            if (packageName.isNullOrBlank()) {
                packageName = "Wisuda Silver"
            }
            if (packagePrice <= 0L) {
                packagePrice = 600000L
            }
            if (packageDuration.isNullOrBlank()) {
                packageDuration = "Durasi 180 Menit • Maksimal 30 Foto"
            }
        }

        packageName = intent.getStringExtra("package_name") ?: packageName
        val extraPrice = intent.getLongExtra("package_price", -1L)
        if (extraPrice > 0L) {
            packagePrice = extraPrice
        }
        packageDuration = intent.getStringExtra("package_duration") ?: packageDuration
        avatarUrl = intent.getStringExtra("avatar")
    }

    private fun loadSessionInfo() {
        val prefs = getSharedPreferences("photogo_prefs", MODE_PRIVATE)
        clientUserId = prefs.getInt("user_id", -1)
        val savedName = prefs.getString("user_name", null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !it.equals("Fotografer", ignoreCase = true) }
        clientName = savedName ?: "Amanda"
    }

    private fun bindViews() {
        val btnBack = findViewById<ImageButton>(R.id.btnBackCheckout)
        btnBack.setOnClickListener { finish() }

        tvCheckoutClientAvatar = findViewById(R.id.tvCheckoutClientAvatar)
        tvCheckoutClientAvatar.text = clientName.firstOrNull()?.uppercaseChar()?.toString() ?: "A"

        ivPhotographerAvatar = findViewById(R.id.ivCheckoutPhotographerAvatar)
        tvAvatarInitial = findViewById(R.id.tvCheckoutAvatarInitial)
        tvPhotographerName = findViewById(R.id.tvCheckoutPhotographerName)
        tvVerifiedBadge = findViewById(R.id.tvCheckoutVerifiedBadge)
        tvRatingBadge = findViewById(R.id.tvCheckoutRatingBadge)
        tvSessionCount = findViewById(R.id.tvCheckoutSessionCount)
        tvCity = findViewById(R.id.tvCheckoutCity)

        tvPackageName = findViewById(R.id.tvCheckoutPackageName)
        tvPackagePrice = findViewById(R.id.tvCheckoutPackagePrice)
        tvPackageDuration = findViewById(R.id.tvCheckoutPackageDuration)

        tvMonthYear = findViewById(R.id.tvCheckoutMonthYear)
        calendarViewCheckout = findViewById(R.id.calendarViewCheckout)
        tvSelectedDateLabel = findViewById(R.id.tvCheckoutSelectedDateLabel)

        cardSlotPagi = findViewById(R.id.cardSlotPagi)
        cardSlotSiang = findViewById(R.id.cardSlotSiang)
        cardSlotSunset = findViewById(R.id.cardSlotSunset)
        tvSlotPagiTime = findViewById(R.id.tvSlotPagiTime)
        tvSlotPagiLabel = findViewById(R.id.tvSlotPagiLabel)
        tvSlotSiangTime = findViewById(R.id.tvSlotSiangTime)
        tvSlotSiangLabel = findViewById(R.id.tvSlotSiangLabel)
        tvSlotSunsetTime = findViewById(R.id.tvSlotSunsetTime)
        tvSlotSunsetLabel = findViewById(R.id.tvSlotSunsetLabel)

        webViewMap = findViewById(R.id.webViewMap)
        btnOpenExternalMap = findViewById(R.id.btnOpenExternalMap)
        btnCheckoutGps = findViewById(R.id.btnCheckoutGps)
        pbLocationLoading = findViewById(R.id.pbLocationLoading)
        etLocation = findViewById(R.id.etCheckoutLocation)
        etNotes = findViewById(R.id.etCheckoutNotes)

        tvBaseFeeLabel = findViewById(R.id.tvCheckoutBaseFeeLabel)
        tvBaseFeeValue = findViewById(R.id.tvCheckoutBaseFeeValue)
        tvAppFeeValue = findViewById(R.id.tvCheckoutAppFeeValue)
        tvPromoValue = findViewById(R.id.tvCheckoutPromoValue)
        tvTotalPriceDetail = findViewById(R.id.tvCheckoutTotalPriceDetail)
        tvTotalPriceBottom = findViewById(R.id.tvCheckoutTotalPriceBottom)

        cardPayQris = findViewById(R.id.cardPayQris)
        cardPayVa = findViewById(R.id.cardPayVa)
        cardPayEwallet = findViewById(R.id.cardPayEwallet)
        rbQris = findViewById(R.id.rbQris)
        rbVa = findViewById(R.id.rbVa)
        rbEwallet = findViewById(R.id.rbEwallet)

        btnConfirmAndPay = findViewById(R.id.btnConfirmAndPay)
        pbLoadingCheckout = findViewById(R.id.pbLoadingCheckout)
    }

    private fun populatePhotographerData() {
        tvPhotographerName.text = photographerName
        tvAvatarInitial.text = makeInitials(photographerName)

        val normalizedAvatar = normalizeImageUrl(avatarUrl)
        if (normalizedAvatar.isNotEmpty()) {
            ivPhotographerAvatar.visibility = View.VISIBLE
            tvAvatarInitial.visibility = View.GONE
            SimpleImageLoader.loadImage(normalizedAvatar, ivPhotographerAvatar)
        } else {
            ivPhotographerAvatar.visibility = View.GONE
            tvAvatarInitial.visibility = View.VISIBLE
        }

        tvRatingBadge.text = "★ ${String.format(Locale.US, "%.1f", photographerRating)}"
        tvSessionCount.text = "• $photographerReviewCount+ Sesi Selesai"
        tvCity.text = "📍 $photographerCity"

        if (etLocation.text.isNullOrBlank()) {
            etLocation.setText("Gedung Laksamana Raja Laut, $photographerCity")
        }

        if (!packageName.isNullOrBlank()) {
            tvPackageName.text = packageName
            val pPrice = if (packagePrice > 0L) packagePrice else pricePerHour * 2
            tvPackagePrice.text = "Rp ${formatRupiah(pPrice)}"
            tvPackageDuration.text = packageDuration.takeIf { !it.isNullOrBlank() }
                ?: "Paket Spesial Pemotretan • Termasuk Edit Foto HD"
            currentBaseFee = pPrice
        } else {
            tvPackageName.text = "Sesi Pemotretan Standard"
            tvPackagePrice.text = "Rp ${formatRupiah(pricePerHour)} / jam"
            tvPackageDuration.text = "Durasi 2 Jam Pemotretan • Termasuk Edit 15 Foto HD"
            currentBaseFee = pricePerHour * 2
        }
    }

    // --- INLINE CALENDAR MANAGEMENT ---

    private fun setupInlineCalendar() {
        calendarViewCheckout.minDate = System.currentTimeMillis() - 1000
        calendarViewCheckout.date = selectedCalendar.timeInMillis

        calendarViewCheckout.setOnDateChangeListener { _, year, month, dayOfMonth ->
            selectedCalendar.set(Calendar.YEAR, year)
            selectedCalendar.set(Calendar.MONTH, month)
            selectedCalendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)
            updateSelectedDateUI()
        }

        updateSelectedDateUI()
    }

    private fun updateSelectedDateUI() {
        val monthYearHeaderFormat = SimpleDateFormat("MMMM yyyy", Locale("in", "ID"))
        val fullDisplayFormat = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale("in", "ID"))
        val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        val monthHeaderTitle = monthYearHeaderFormat.format(selectedCalendar.time)
        tvMonthYear.text = "📅 ${monthHeaderTitle.replaceFirstChar { it.uppercaseChar() }}"

        val displayDate = fullDisplayFormat.format(selectedCalendar.time)
        selectedIsoDate = isoFormat.format(selectedCalendar.time)

        tvSelectedDateLabel.text = "Tanggal Terpilih: $displayDate"
    }

    // --- INTERACTIVE MAP IN WEBVIEW ---

    private inner class AndroidMapBridge {
        @JavascriptInterface
        fun onLocationSelected(lat: Double, lng: Double) {
            runOnUiThread {
                currentLat = lat
                currentLng = lng
                reverseGeocodeLocation(lat, lng)
            }
        }
    }

    private fun setupInteractiveMap() {
        val webSettings = webViewMap.settings
        webSettings.javaScriptEnabled = true
        webSettings.domStorageEnabled = true
        webSettings.userAgentString = "PhotoGoApp/1.0 (${applicationContext.packageName}; Android)"
        webViewMap.addJavascriptInterface(AndroidMapBridge(), "AndroidMapBridge")

        val htmlContent = """
            <!DOCTYPE html>
            <html>
            <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
            <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
            <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
            <style>
              html, body, #map { width: 100%; height: 100%; margin: 0; padding: 0; background: #EFF6FF; }
              .leaflet-control-attribution { display: none !important; }
            </style>
            </head>
            <body>
            <div id="map"></div>
            <script>
              var defaultLat = $currentLat;
              var defaultLng = $currentLng;
              var map = L.map('map', { zoomControl: false }).setView([defaultLat, defaultLng], 15);

              var osmTile = L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
                  maxZoom: 19
              }).addTo(map);

              osmTile.on('tileerror', function() {
                  L.tileLayer('https://a.basemaps.cartocdn.com/light_all/{z}/{x}/{y}.png', { maxZoom: 19 }).addTo(map);
              });

              var marker = L.marker([defaultLat, defaultLng], { draggable: true }).addTo(map);

              function setMapPosition(lat, lng) {
                  var newLatLng = new L.LatLng(lat, lng);
                  marker.setLatLng(newLatLng);
                  map.setView(newLatLng, 16);
              }

              marker.on('dragend', function(e) {
                  var coord = marker.getLatLng();
                  if (window.AndroidMapBridge) {
                      window.AndroidMapBridge.onLocationSelected(coord.lat, coord.lng);
                  }
              });

              map.on('click', function(e) {
                  var lat = e.latlng.lat;
                  var lng = e.latlng.lng;
                  marker.setLatLng(e.latlng);
                  if (window.AndroidMapBridge) {
                      window.AndroidMapBridge.onLocationSelected(lat, lng);
                  }
              });
            </script>
            </body>
            </html>
        """.trimIndent()

        webViewMap.loadDataWithBaseURL("https://tile.openstreetmap.org", htmlContent, "text/html", "UTF-8", null)

        btnOpenExternalMap.setOnClickListener {
            val uri = Uri.parse("geo:$currentLat,$currentLng?q=$currentLat,$currentLng(Titik+Lokasi+Pemotretan)")
            val intent = Intent(Intent.ACTION_VIEW, uri)
            try {
                startActivity(intent)
            } catch (_: Exception) {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/?q=$currentLat,$currentLng"))
                startActivity(browserIntent)
            }
        }
    }

    private fun setupInteractions() {
        cardSlotPagi.setOnClickListener { selectTimeSlot("09:00 - 11:00") }
        cardSlotSiang.setOnClickListener { selectTimeSlot("13:00 - 15:00") }
        cardSlotSunset.setOnClickListener { selectTimeSlot("16:00 - 18:00") }

        btnCheckoutGps.setOnClickListener { checkLocationPermissionAndFetch() }

        cardPayQris.setOnClickListener { selectPaymentMethod("QRIS Instant") }
        cardPayVa.setOnClickListener { selectPaymentMethod("Virtual Account Bank") }
        cardPayEwallet.setOnClickListener { selectPaymentMethod("Dompet Digital") }

        btnConfirmAndPay.setOnClickListener {
            handleConfirmBooking()
        }
    }

    private fun selectTimeSlot(slot: String) {
        selectedTimeSlot = slot

        val slots = listOf(
            Triple(cardSlotPagi, tvSlotPagiTime, tvSlotPagiLabel),
            Triple(cardSlotSiang, tvSlotSiangTime, tvSlotSiangLabel),
            Triple(cardSlotSunset, tvSlotSunsetTime, tvSlotSunsetLabel)
        )

        val activeIndex = when (slot) {
            "09:00 - 11:00" -> 0
            "16:00 - 18:00" -> 2
            else -> 1
        }

        slots.forEachIndexed { idx, (card, tvTime, tvLabel) ->
            val isSelected = idx == activeIndex
            if (isSelected) {
                card.setCardBackgroundColor(Color.parseColor("#1E3A8A"))
                card.strokeWidth = 0
                tvTime.setTextColor(Color.WHITE)
                tvLabel.setTextColor(Color.parseColor("#DBEAFE"))
                tvLabel.text = "Terpilih"
            } else {
                card.setCardBackgroundColor(Color.parseColor("#F8FAFC"))
                card.strokeColor = Color.parseColor("#E2E8F0")
                card.strokeWidth = 3
                tvTime.setTextColor(Color.parseColor("#0F172A"))
                tvLabel.setTextColor(Color.parseColor("#64748B"))
                tvLabel.text = when (idx) {
                    0 -> "Pagi"
                    2 -> "Sunset"
                    else -> "Siang"
                }
            }
        }
    }

    private fun selectPaymentMethod(method: String) {
        selectedPaymentMethod = method
        rbQris.isChecked = method == "QRIS Instant"
        rbVa.isChecked = method == "Virtual Account Bank"
        rbEwallet.isChecked = method == "Dompet Digital"

        cardPayQris.setCardBackgroundColor(
            Color.parseColor(if (rbQris.isChecked) "#EFF6FF" else "#F8FAFC")
        )
        cardPayQris.strokeColor = Color.parseColor(
            if (rbQris.isChecked) "#1D4ED8" else "#E2E8F0"
        )
        cardPayQris.strokeWidth = if (rbQris.isChecked) 6 else 3

        cardPayVa.setCardBackgroundColor(
            Color.parseColor(if (rbVa.isChecked) "#EFF6FF" else "#F8FAFC")
        )
        cardPayVa.strokeColor = Color.parseColor(
            if (rbVa.isChecked) "#1D4ED8" else "#E2E8F0"
        )
        cardPayVa.strokeWidth = if (rbVa.isChecked) 6 else 3

        cardPayEwallet.setCardBackgroundColor(
            Color.parseColor(if (rbEwallet.isChecked) "#EFF6FF" else "#F8FAFC")
        )
        cardPayEwallet.strokeColor = Color.parseColor(
            if (rbEwallet.isChecked) "#1D4ED8" else "#E2E8F0"
        )
        cardPayEwallet.strokeWidth = if (rbEwallet.isChecked) 6 else 3
    }

    private fun calculateTotal() {
        tvBaseFeeLabel.text = "Biaya Sesi / Paket"
        tvBaseFeeValue.text = "Rp ${formatRupiah(currentBaseFee)}"
        tvAppFeeValue.text = "Rp ${formatRupiah(appFee)}"
        tvPromoValue.text = "-Rp ${formatRupiah(promoDiscount)}"

        currentTotal = (currentBaseFee + appFee - promoDiscount).coerceAtLeast(0L)
        val formattedTotal = "Rp ${formatRupiah(currentTotal)}"
        tvTotalPriceDetail.text = formattedTotal
        tvTotalPriceBottom.text = formattedTotal
    }

    // --- GPS LOCATION & PERMISSION HANDLING ---

    private fun checkLocationPermissionAndFetch() {
        val finePermission = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarsePermission = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)

        if (finePermission != PackageManager.PERMISSION_GRANTED && coarsePermission != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                LOCATION_PERMISSION_REQ_CODE
            )
        } else {
            fetchDeviceGpsLocation()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LOCATION_PERMISSION_REQ_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                fetchDeviceGpsLocation()
            } else {
                Toast.makeText(this, "Izin lokasi diperlukan untuk mengisi alamat via GPS.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun fetchDeviceGpsLocation() {
        val locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (locationManager == null) {
            Toast.makeText(this, "Layanan lokasi tidak tersedia di perangkat.", Toast.LENGTH_SHORT).show()
            return
        }

        val isGpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        val isNetworkEnabled = locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)

        if (!isGpsEnabled && !isNetworkEnabled) {
            Toast.makeText(this, "GPS/Layanan lokasi HP mati. Silakan aktifkan GPS perangkat.", Toast.LENGTH_LONG).show()
            return
        }

        pbLocationLoading.visibility = View.VISIBLE
        btnCheckoutGps.isEnabled = false

        ioExecutor.execute {
            var location: Location? = null

            try {
                if (isGpsEnabled && ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    location = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                }
                if (location == null && isNetworkEnabled && ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    location = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                }
            } catch (_: Exception) {
            }

            if (location != null) {
                currentLat = location.latitude
                currentLng = location.longitude
                runOnUiThread {
                    webViewMap.evaluateJavascript("setMapPosition($currentLat, $currentLng);", null)
                }
                reverseGeocodeLocation(location.latitude, location.longitude)
            } else {
                runOnUiThread {
                    pbLocationLoading.visibility = View.GONE
                    btnCheckoutGps.isEnabled = true
                    Toast.makeText(this, "Gagal mendapatkan koordinat GPS terkini. Silakan masukkan alamat manual.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun reverseGeocodeLocation(lat: Double, lng: Double) {
        try {
            val geocoder = Geocoder(this, Locale("in", "ID"))
            val addresses = geocoder.getFromLocation(lat, lng, 1)

            val fullAddress = if (!addresses.isNullOrEmpty()) {
                val addr = addresses[0]
                val line0 = addr.getAddressLine(0).orEmpty()
                val cleanedLine0 = line0
                    .replace(Regex("^[A-Z0-9]{4,6}\\+[A-Z0-9]{2,4},?\\s*"), "")
                    .trim()

                if (cleanedLine0.isNotBlank()) {
                    cleanedLine0
                } else {
                    val parts = listOfNotNull(
                        addr.thoroughfare?.takeIf { it.isNotBlank() },
                        addr.subLocality?.takeIf { it.isNotBlank() },
                        (addr.locality ?: addr.subAdminArea)?.takeIf { it.isNotBlank() }
                    )
                    if (parts.isNotEmpty()) parts.joinToString(", ") else "Lokasi GPS ($lat, $lng)"
                }
            } else {
                "Lokasi GPS ($lat, $lng)"
            }

            runOnUiThread {
                pbLocationLoading.visibility = View.GONE
                btnCheckoutGps.isEnabled = true
                etLocation.setText(fullAddress)
                Toast.makeText(this, "📍 Alamat lokasi diperbarui!", Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {
            runOnUiThread {
                pbLocationLoading.visibility = View.GONE
                btnCheckoutGps.isEnabled = true
                etLocation.setText("Lokasi Terkini ($lat, $lng)")
                Toast.makeText(this, "Koordinat GPS didapatkan ($lat, $lng)", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // --- CONFIRMATION & ORDER SUBMISSION ---

    private fun handleConfirmBooking() {
        val location = etLocation.text?.toString()?.trim().orEmpty()
        val notes = etNotes.text?.toString()?.trim().orEmpty()

        if (selectedIsoDate.isBlank() || location.isBlank()) {
            Toast.makeText(this, "Lokasi dan tanggal pemotretan wajib diisi.", Toast.LENGTH_SHORT).show()
            return
        }

        btnConfirmAndPay.isEnabled = false
        btnConfirmAndPay.text = ""
        pbLoadingCheckout.visibility = View.VISIBLE

        val startTime = selectedTimeSlot.split("-").firstOrNull()?.trim() ?: "13:00"
        val scheduledAtString = "$selectedIsoDate $startTime:00"

        val pProfileId = if (photographerId > 0) photographerId else 1
        val pPackageId = if (packageId > 0) packageId else if (pProfileId == 3) 2 else 1

        val request = CreateBookingRequest(
            photographerProfileId = pProfileId,
            packageId = pPackageId,
            scheduledAt = scheduledAtString,
            locationAddress = location
        )

        lifecycleScope.launch {
            try {
                val response = ApiClient.apiService.createBooking(request)
                if (response.isSuccessful && response.body() != null) {
                    val bookingData = response.body()?.data
                    val generatedOrderCode = bookingData?.bookingCode ?: "#PG-${(1000..9999).random()}"
                    val bookingId = bookingData?.id ?: (1000..9999).random()
                    val serverTotal = bookingData?.totalAmount ?: 0L
                    val finalPaidAmount = if (serverTotal > 0L && serverTotal < currentBaseFee) {
                        serverTotal
                    } else {
                        currentTotal
                    }

                    val newOrderJson = JSONObject().apply {
                        put("id", bookingId)
                        put("orderCode", generatedOrderCode)
                        put("order_code", generatedOrderCode)
                        put("photographerId", pProfileId)
                        put("id_profile", pProfileId)
                        put("photographerName", photographerName)
                        put("photographerAvatar", avatarUrl)
                        put("category", packageName ?: "Wisuda & Portrait Specialist")
                        put("eventDate", selectedIsoDate)
                        put("timeSlot", selectedTimeSlot)
                        put("location", location)
                        put("notes", notes)
                        put("paymentMethod", selectedPaymentMethod)
                        put("totalPrice", finalPaidAmount)
                        put("status", "pending_payment")
                    }

                    saveNewOrderToLocalStorage(newOrderJson)

                    pbLoadingCheckout.visibility = View.GONE
                    btnConfirmAndPay.isEnabled = true
                    btnConfirmAndPay.text = "Konfirmasi & Bayar"

                    showOrderSuccessPopup(newOrderJson)
                } else {
                    val rawError = response.errorBody()?.string()
                    val errorMessage = ApiClient.parseError(rawError)
                    pbLoadingCheckout.visibility = View.GONE
                    btnConfirmAndPay.isEnabled = true
                    btnConfirmAndPay.text = "Konfirmasi & Bayar"

                    AlertDialog.Builder(this@BookingCheckoutActivity)
                        .setTitle("Gagal Membuat Booking (HTTP ${response.code()})")
                        .setMessage(errorMessage)
                        .setPositiveButton("Tutup", null)
                        .show()
                }
            } catch (e: Exception) {
                pbLoadingCheckout.visibility = View.GONE
                btnConfirmAndPay.isEnabled = true
                btnConfirmAndPay.text = "Konfirmasi & Bayar"

                Toast.makeText(
                    this@BookingCheckoutActivity,
                    "Gagal terhubung ke server: ${e.localizedMessage ?: e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun saveNewOrderToLocalStorage(newOrder: JSONObject) {
        try {
            val prefs = getSharedPreferences("photogo_prefs", MODE_PRIVATE)
            val existingJsonStr = prefs.getString("client_orders_cache", "[]")
            val array = try { JSONArray(existingJsonStr) } catch (_: Exception) { JSONArray() }

            val newArray = JSONArray()
            newArray.put(newOrder)
            for (i in 0 until array.length()) {
                newArray.put(array.get(i))
            }

            prefs.edit().putString("client_orders_cache", newArray.toString()).apply()
        } catch (_: Exception) {
        }
    }

    private fun showOrderSuccessPopup(orderJson: JSONObject) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_order_success, null)
        val tvPopSubtitle = dialogView.findViewById<TextView>(R.id.tvPopSubtitle)
        val tvPopOrderCode = dialogView.findViewById<TextView>(R.id.tvPopOrderCode)
        val tvPopPhotographerName = dialogView.findViewById<TextView>(R.id.tvPopPhotographerName)
        val tvPopSchedule = dialogView.findViewById<TextView>(R.id.tvPopSchedule)
        val tvPopTotalPrice = dialogView.findViewById<TextView>(R.id.tvPopTotalPrice)
        val btnPopViewOrders = dialogView.findViewById<MaterialButton>(R.id.btnPopViewOrders)

        val orderCode = orderJson.optString("orderCode", "#PG-9304")
        val pName = orderJson.optString("photographerName", photographerName)
        val date = orderJson.optString("eventDate", selectedIsoDate)
        val slot = orderJson.optString("timeSlot", selectedTimeSlot)
        val method = orderJson.optString("paymentMethod", selectedPaymentMethod)
        val total = orderJson.optLong("totalPrice", currentTotal)

        tvPopSubtitle.text = "Pembayaran terkonfirmasi via $method"
        tvPopOrderCode.text = orderCode
        tvPopPhotographerName.text = pName
        tvPopSchedule.text = "$date ($slot)"
        tvPopTotalPrice.text = "Rp ${formatRupiah(total)}"

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(false)
            .create()

        btnPopViewOrders.setOnClickListener {
            dialog.dismiss()
            val intent = Intent(this, ClientOrdersActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(intent)
            finish()
        }

        dialog.show()
    }

    private fun normalizeImageUrl(rawUrl: String?): String {
        return ApiClient.normalizeImageUrl(rawUrl)
    }

    private fun formatRupiah(amount: Long): String {
        val localeId = Locale.forLanguageTag("id-ID")
        return NumberFormat.getNumberInstance(localeId).format(amount)
    }

    private fun makeInitials(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "FG"
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.ROOT)
            else -> "${parts.first().first()}${parts.last().first()}".uppercase(Locale.ROOT)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ioExecutor.shutdown()
    }
}
package id.ac.polbeng.erikaardini.photogoapp

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SwitchCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.NumberFormat
import java.util.Locale

class PhotographerPackagesActivity : AppCompatActivity() {

    private var profileId: Int = -1
    private var userName: String = "Fotografer"
    private var activeFetchCall: Call? = null

    private lateinit var tvSummary: TextView
    private lateinit var rvPackages: RecyclerView
    private lateinit var tvEmptyPackages: TextView
    private lateinit var adapter: PackagesAdapter
    private val packagesList = mutableListOf<JSONObject>()

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_photographer_packages)

        ApiClient.init(applicationContext)
        resolveProfileSession()

        tvSummary = findViewById(R.id.tvPackagesSummary)
        rvPackages = findViewById(R.id.rvPhotographerPackages)
        tvEmptyPackages = findViewById(R.id.tvEmptyPackages)

        adapter = PackagesAdapter(
            items = emptyList(),
            onEditClick = { item -> showPackageFormDialog(existingPackage = item) },
            onDeleteClick = { item -> confirmDeletePackage(item) },
            onToggleActive = { item, isChecked -> togglePackageActiveRequest(item, isChecked) }
        )
        rvPackages.layoutManager = LinearLayoutManager(this)
        rvPackages.adapter = adapter

        findViewById<ImageButton>(R.id.btnBackPackages)?.setOnClickListener {
            finish()
            overridePendingTransition(0, 0)
        }

        findViewById<MaterialButton>(R.id.btnCreatePackage)?.setOnClickListener {
            val token = SessionManager.getAuthToken(this)
            if (token.isNullOrBlank()) {
                Toast.makeText(this, "Sesi login tidak ditemukan. Silakan login kembali.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            showPackageFormDialog(existingPackage = null)
        }
    }

    override fun onResume() {
        super.onResume()
        overridePendingTransition(0, 0)
        resolveProfileSession()
        fetchPackages()
    }

    private fun resolveProfileSession() {
        val intentProfileId = intent.getIntExtra("EXTRA_PROFILE_ID", -1)
        val intentUserName = intent.getStringExtra("EXTRA_USER_NAME")

        userName = SessionManager.getUserName(this, intentUserName)

        val currentValidId = if (profileId > 0) profileId else -1
        val candidateId = if (currentValidId > 0) currentValidId else intentProfileId
        profileId = SessionManager.getProfileId(this, candidateId)

        if (profileId > 0) {
            SessionManager.savePhotographerSession(this, profileId, userName)
        }
    }

    private fun fetchPackages() {
        activeFetchCall?.cancel()
        activeFetchCall = null

        val token = SessionManager.getAuthToken(this)
        if (token.isNullOrBlank()) {
            packagesList.clear()
            showFetchError(
                summaryText = "Sesi login tidak ditemukan",
                detailMessage = "Sesi login tidak ditemukan atau telah berakhir. Silakan login kembali."
            )
            return
        }

        tvSummary.text = "Memuat paket..."
        val url = "${ApiClient.BASE_URL}photographer/packages"

        val request = ApiClient.authenticatedRequestBuilder(this, url)
            .get()
            .build()

        val call = ApiClient.okHttpClient.newCall(request)
        activeFetchCall = call

        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (call.isCanceled()) return
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    val reason = e.localizedMessage ?: e.message ?: "Tidak dapat terhubung ke server"
                    showFetchError(
                        summaryText = "Gagal memuat paket",
                        detailMessage = "Gagal memuat paket: $reason"
                    )
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val code = response.code
                val isSuccessful = response.isSuccessful
                val bodyStr = response.use { it.body?.string().orEmpty() }
                android.util.Log.d("PhotographerPackages", "GET packages status: $code, body: $bodyStr")

                if (call.isCanceled()) return

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (isSuccessful) {
                        val parsed = parsePackagesArray(bodyStr)
                        packagesList.clear()
                        packagesList.addAll(parsed)
                        renderPackages()
                    } else if (code == 401) {
                        packagesList.clear()
                        val serverMsg = ApiClient.parseError(bodyStr)
                        val detail = if (serverMsg.isNotBlank() && !serverMsg.equals("Unauthenticated.", ignoreCase = true)) {
                            "Sesi login tidak valid atau telah berakhir (401): $serverMsg. Silakan login kembali."
                        } else {
                            "Sesi login tidak valid atau telah berakhir (401 Unauthenticated). Silakan login kembali."
                        }
                        showFetchError(
                            summaryText = "Gagal memuat paket (401 Unauthenticated)",
                            detailMessage = detail
                        )
                    } else {
                        val errorMsg = ApiClient.parseError(bodyStr)
                        showFetchError(
                            summaryText = "Gagal memuat paket (HTTP $code)",
                            detailMessage = "Gagal memuat paket (HTTP $code): $errorMsg"
                        )
                    }
                }
            }
        })
    }

    private fun parsePackagesArray(bodyStr: String): List<JSONObject> {
        val result = mutableListOf<JSONObject>()
        val trimmed = bodyStr.trim()
        if (trimmed.isEmpty()) return result

        try {
            val array: JSONArray? = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                val root = JSONObject(trimmed)
                when {
                    root.optJSONArray("data") != null -> root.optJSONArray("data")
                    root.optJSONObject("data")?.optJSONArray("data") != null -> root.optJSONObject("data")?.optJSONArray("data")
                    root.optJSONObject("data")?.optJSONArray("packages") != null -> root.optJSONObject("data")?.optJSONArray("packages")
                    root.optJSONArray("packages") != null -> root.optJSONArray("packages")
                    else -> null
                }
            }
            if (array != null) {
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.let { result.add(it) }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("PhotographerPackages", "Error parsing packages JSON: ${e.message}", e)
        }
        return result
    }

    private fun showFetchError(summaryText: String, detailMessage: String) {
        if (isFinishing || isDestroyed) return
        tvSummary.text = summaryText
        adapter.updateData(packagesList.toList())

        if (packagesList.isEmpty()) {
            rvPackages.visibility = View.GONE
            tvEmptyPackages.visibility = View.VISIBLE
            tvEmptyPackages.text = detailMessage
        } else {
            rvPackages.visibility = View.VISIBLE
            tvEmptyPackages.visibility = View.GONE
        }

        Toast.makeText(this, detailMessage, Toast.LENGTH_LONG).show()
    }

    private fun isPackageActive(item: JSONObject): Boolean {
        return when (val activeVal = item.opt("is_active")) {
            is Boolean -> activeVal
            is Number -> activeVal.toInt() != 0
            is String -> activeVal.equals("true", true) || activeVal == "1" || activeVal.equals("aktif", true)
            else -> true
        }
    }

    private fun updateSummaryOnly() {
        val total = packagesList.size
        val activeCount = packagesList.count { isPackageActive(it) }
        tvSummary.text = "$total Paket Terdaftar • $activeCount Aktif"
    }

    private fun renderPackages() {
        if (isFinishing || isDestroyed) return
        try {
            updateSummaryOnly()
            adapter.updateData(packagesList.toList())

            if (packagesList.isEmpty()) {
                rvPackages.visibility = View.GONE
                tvEmptyPackages.visibility = View.VISIBLE
                tvEmptyPackages.text = "Belum ada paket layanan foto. Tekan + Buat Paket untuk menambahkan."
            } else {
                rvPackages.visibility = View.VISIBLE
                tvEmptyPackages.visibility = View.GONE
            }
        } catch (e: Exception) {
            tvSummary.text = "Gagal menampilkan paket"
            Toast.makeText(this, "Error render: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    private fun showPackageFormDialog(existingPackage: JSONObject? = null) {
        val isEdit = existingPackage != null
        val view = layoutInflater.inflate(R.layout.dialog_package_form, null)

        val tvTitle = view.findViewById<TextView>(R.id.tvDialogPackageTitle)
        val btnClose = view.findViewById<ImageButton>(R.id.btnClosePackageDialog)
        val etName = view.findViewById<EditText>(R.id.etPackageName)
        val etPrice = view.findViewById<EditText>(R.id.etPackagePrice)
        val spDuration = view.findViewById<Spinner>(R.id.spPackageDuration)
        val etDescription = view.findViewById<EditText>(R.id.etPackageDescription)
        val btnSave = view.findViewById<MaterialButton>(R.id.btnSavePackageModal)
        val btnCancel = view.findViewById<MaterialButton>(R.id.btnCancelPackageModal)

        val durations = listOf("1 Jam", "2 Jam", "3 Jam", "4 Jam", "6 Jam", "8 Jam", "Full Day")
        val spinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, durations)
        spDuration.adapter = spinnerAdapter

        tvTitle.text = if (isEdit) "Edit Paket" else "Tambah Paket Baru"
        btnSave.text = if (isEdit) "Simpan Perubahan" else "Simpan Paket"

        if (isEdit && existingPackage != null) {
            etName.setText(existingPackage.optString("title", existingPackage.optString("package_name", "")))
            val rawPrice = existingPackage.optDouble("price", 0.0)
            if (rawPrice > 0.0) {
                etPrice.setText(rawPrice.toLong().toString())
            }
            val desc = existingPackage.optString("description", "")
            etDescription.setText(if (desc.equals("null", ignoreCase = true)) "" else desc)

            val durationMinutes = existingPackage.optInt("duration_minutes", 0)
            val durationRaw = if (durationMinutes > 0) {
                "${(durationMinutes / 60).coerceAtLeast(1)} Jam"
            } else {
                existingPackage.optString("duration_hours", existingPackage.optString("duration", ""))
            }
            val matchedIndex = durations.indexOfFirst {
                it.equals(durationRaw, ignoreCase = true) ||
                        it.startsWith(durationRaw.substringBefore(" "))
            }
            if (matchedIndex >= 0) {
                spDuration.setSelection(matchedIndex)
            }
        } else {
            val defaultIdx = durations.indexOf("2 Jam")
            if (defaultIdx >= 0) spDuration.setSelection(defaultIdx)
        }

        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .create()

        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM)
        }

        btnClose.setOnClickListener { dialog.dismiss() }
        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSave.setOnClickListener {
            val name = etName.text.toString().trim()
            val priceText = etPrice.text.toString().trim()
            val durationLabel = spDuration.selectedItem?.toString().orEmpty()
            val description = etDescription.text.toString().trim()

            if (name.isEmpty()) {
                etName.error = "Nama paket wajib diisi"
                return@setOnClickListener
            }

            val price = priceText.toDoubleOrNull()
            if (price == null || price <= 0.0) {
                etPrice.error = "Harga wajib diisi dengan angka valid"
                return@setOnClickListener
            }

            val durationHours = parseDurationHours(durationLabel)

            dialog.dismiss()
            if (isEdit && existingPackage != null) {
                val packageId = existingPackage.optInt("id", existingPackage.optInt("id_package", -1))
                val isActive = isPackageActive(existingPackage)
                updatePackageRequest(packageId, name, price, durationHours, description, isActive)
            } else {
                createPackageRequest(name, price, durationHours, description)
            }
        }

        dialog.show()
    }

    private fun parseDurationHours(label: String): Double {
        if (label.equals("Full Day", ignoreCase = true)) return 8.0
        val numberPart = label.substringBefore(" ").trim()
        return numberPart.toDoubleOrNull() ?: 2.0
    }

    private fun createPackageRequest(
        packageName: String,
        price: Double,
        durationHours: Double,
        description: String
    ) {
        val token = SessionManager.getAuthToken(this)
        if (token.isNullOrBlank()) {
            Toast.makeText(this, "Sesi login tidak ditemukan. Silakan login kembali.", Toast.LENGTH_LONG).show()
            return
        }

        val url = "${ApiClient.BASE_URL}photographer/packages"
        val durationMinutes = (durationHours * 60).toInt().coerceAtLeast(15)

        val payload = JSONObject().apply {
            put("title", packageName)
            put("package_name", packageName)
            put("price", price.toLong())
            put("duration_minutes", durationMinutes)
            put("duration_hours", durationHours)
            put("max_photos", 30)
            put("description", description)
            put("is_active", true)
        }.toString()

        val requestBody = payload.toRequestBody("application/json".toMediaTypeOrNull())
        val request = ApiClient.authenticatedRequestBuilder(this, url)
            .post(requestBody)
            .build()

        ApiClient.okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(this@PhotographerPackagesActivity, "Koneksi gagal: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val code = response.code
                val isSuccessful = response.isSuccessful
                val bodyStr = response.use { it.body?.string().orEmpty() }
                android.util.Log.d("PhotographerPackages", "POST package status: $code, body: $bodyStr")

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (isSuccessful) {
                        Toast.makeText(this@PhotographerPackagesActivity, "Paket berhasil disimpan", Toast.LENGTH_SHORT).show()
                        fetchPackages()
                    } else if (code == 401) {
                        Toast.makeText(
                            this@PhotographerPackagesActivity,
                            "Sesi login berakhir (401 Unauthenticated). Silakan login kembali.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        val errorMsg = ApiClient.parseError(bodyStr)
                        Toast.makeText(this@PhotographerPackagesActivity, "Gagal menyimpan (HTTP $code): $errorMsg", Toast.LENGTH_LONG).show()
                    }
                }
            }
        })
    }

    private fun updatePackageRequest(
        packageId: Int,
        packageName: String,
        price: Double,
        durationHours: Double,
        description: String,
        isActive: Boolean
    ) {
        if (packageId <= 0) {
            Toast.makeText(this, "ID paket tidak valid untuk diperbarui", Toast.LENGTH_SHORT).show()
            return
        }

        val token = SessionManager.getAuthToken(this)
        if (token.isNullOrBlank()) {
            Toast.makeText(this, "Sesi login tidak ditemukan. Silakan login kembali.", Toast.LENGTH_LONG).show()
            return
        }

        val url = "${ApiClient.BASE_URL}photographer/packages/$packageId"
        val durationMinutes = (durationHours * 60).toInt().coerceAtLeast(15)

        val payload = JSONObject().apply {
            put("title", packageName)
            put("package_name", packageName)
            put("price", price.toLong())
            put("duration_minutes", durationMinutes)
            put("duration_hours", durationHours)
            put("max_photos", 30)
            put("description", description)
            put("is_active", isActive)
        }.toString()

        val requestBody = payload.toRequestBody("application/json".toMediaTypeOrNull())
        val request = ApiClient.authenticatedRequestBuilder(this, url)
            .put(requestBody)
            .build()

        ApiClient.okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(this@PhotographerPackagesActivity, "Koneksi gagal: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val code = response.code
                val isSuccessful = response.isSuccessful
                val bodyStr = response.use { it.body?.string().orEmpty() }
                android.util.Log.d("PhotographerPackages", "PUT package status: $code, body: $bodyStr")

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (isSuccessful) {
                        Toast.makeText(this@PhotographerPackagesActivity, "Perubahan paket berhasil disimpan", Toast.LENGTH_SHORT).show()
                        fetchPackages()
                    } else if (code == 401) {
                        Toast.makeText(
                            this@PhotographerPackagesActivity,
                            "Sesi login berakhir (401 Unauthenticated). Silakan login kembali.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        val errorMsg = ApiClient.parseError(bodyStr)
                        Toast.makeText(this@PhotographerPackagesActivity, "Gagal menyimpan (HTTP $code): $errorMsg", Toast.LENGTH_LONG).show()
                    }
                }
            }
        })
    }

    private fun confirmDeletePackage(item: JSONObject) {
        val packageId = item.optInt("id", item.optInt("id_package", -1))
        val name = item.optString("title", item.optString("package_name", "paket ini"))
        if (packageId <= 0) {
            Toast.makeText(this, "ID paket tidak valid", Toast.LENGTH_SHORT).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Hapus Paket")
            .setMessage("Yakin ingin menghapus paket \"$name\"?")
            .setPositiveButton("Hapus") { _, _ ->
                deletePackageRequest(packageId)
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun deletePackageRequest(packageId: Int) {
        val token = SessionManager.getAuthToken(this)
        if (token.isNullOrBlank()) {
            Toast.makeText(this, "Sesi login tidak ditemukan. Silakan login kembali.", Toast.LENGTH_LONG).show()
            return
        }

        val url = "${ApiClient.BASE_URL}photographer/packages/$packageId"
        val request = ApiClient.authenticatedRequestBuilder(this, url)
            .delete()
            .build()

        ApiClient.okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(this@PhotographerPackagesActivity, "Koneksi gagal: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val code = response.code
                val isSuccessful = response.isSuccessful
                val bodyStr = response.use { it.body?.string().orEmpty() }
                android.util.Log.d("PhotographerPackages", "DELETE package status: $code, body: $bodyStr")

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (isSuccessful) {
                        Toast.makeText(this@PhotographerPackagesActivity, "Paket berhasil dihapus", Toast.LENGTH_SHORT).show()
                        fetchPackages()
                    } else if (code == 401) {
                        Toast.makeText(
                            this@PhotographerPackagesActivity,
                            "Sesi login berakhir (401 Unauthenticated). Silakan login kembali.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        val errorMsg = ApiClient.parseError(bodyStr)
                        Toast.makeText(this@PhotographerPackagesActivity, "Gagal menghapus (HTTP $code): $errorMsg", Toast.LENGTH_LONG).show()
                    }
                }
            }
        })
    }

    private fun togglePackageActiveRequest(item: JSONObject, isChecked: Boolean) {
        val packageId = item.optInt("id", item.optInt("id_package", -1))
        if (packageId <= 0) return

        val token = SessionManager.getAuthToken(this)
        if (token.isNullOrBlank()) {
            Toast.makeText(this, "Sesi login tidak ditemukan. Silakan login kembali.", Toast.LENGTH_LONG).show()
            renderPackages()
            return
        }

        val url = "${ApiClient.BASE_URL}photographer/packages/$packageId"
        val title = item.optString("title", item.optString("package_name", "Paket Layanan"))
        val price = item.optDouble("price", 0.0).toLong()
        val durationMinutes = item.optInt("duration_minutes", 120).coerceAtLeast(15)
        val durationHours = item.optDouble("duration_hours", durationMinutes / 60.0)
        val maxPhotos = item.optInt("max_photos", 30)
        val rawDesc = item.optString("description", "")
        val description = if (rawDesc.equals("null", ignoreCase = true)) "" else rawDesc

        val payload = JSONObject().apply {
            put("title", title)
            put("package_name", title)
            put("price", price)
            put("duration_minutes", durationMinutes)
            put("duration_hours", durationHours)
            put("max_photos", maxPhotos)
            put("description", description)
            put("is_active", isChecked)
        }.toString()

        val requestBody = payload.toRequestBody("application/json".toMediaTypeOrNull())
        val request = ApiClient.authenticatedRequestBuilder(this, url)
            .put(requestBody)
            .build()

        ApiClient.okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(
                        this@PhotographerPackagesActivity,
                        "Gagal memperbarui status paket: ${e.localizedMessage ?: e.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                    renderPackages()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val code = response.code
                val isSuccessful = response.isSuccessful
                val bodyStr = response.use { it.body?.string().orEmpty() }

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (isSuccessful) {
                        item.put("is_active", isChecked)
                        renderPackages()
                    } else {
                        val msg = if (code == 401) {
                            "Sesi login berakhir (401 Unauthenticated). Silakan login kembali."
                        } else {
                            "Gagal memperbarui status (HTTP $code): ${ApiClient.parseError(bodyStr)}"
                        }
                        Toast.makeText(this@PhotographerPackagesActivity, msg, Toast.LENGTH_LONG).show()
                        renderPackages()
                    }
                }
            }
        })
    }

    override fun onDestroy() {
        super.onDestroy()
        activeFetchCall?.cancel()
    }

    private class PackagesAdapter(
        private var items: List<JSONObject>,
        private val onEditClick: (JSONObject) -> Unit,
        private val onDeleteClick: (JSONObject) -> Unit,
        private val onToggleActive: (JSONObject, Boolean) -> Unit
    ) : RecyclerView.Adapter<PackagesAdapter.PackageViewHolder>() {

        fun updateData(newItems: List<JSONObject>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PackageViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_photographer_package, parent, false)
            return PackageViewHolder(view)
        }

        override fun onBindViewHolder(holder: PackageViewHolder, position: Int) {
            holder.bind(items[position], onEditClick, onDeleteClick, onToggleActive)
        }

        override fun getItemCount(): Int = items.size

        class PackageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val tvName: TextView = itemView.findViewById(R.id.tvItemPackageName)
            private val tvStatus: TextView = itemView.findViewById(R.id.tvItemPackageStatus)
            private val tvPriceDuration: TextView = itemView.findViewById(R.id.tvItemPackagePriceDuration)
            private val tvDesc: TextView = itemView.findViewById(R.id.tvItemPackageDesc)
            private val switchActive: SwitchCompat = itemView.findViewById(R.id.switchPackageActive)
            private val btnEdit: View = itemView.findViewById(R.id.btnEditPackage)
            private val btnDelete: View = itemView.findViewById(R.id.btnDeletePackage)

            fun bind(
                item: JSONObject,
                onEditClick: (JSONObject) -> Unit,
                onDeleteClick: (JSONObject) -> Unit,
                onToggleActive: (JSONObject, Boolean) -> Unit
            ) {
                val name = item.optString("title", item.optString("package_name", "Paket Layanan"))
                val price = item.optDouble("price", 0.0)
                val durationMinutes = item.optInt("duration_minutes", 0)
                val durationRaw = item.optString("duration_hours", item.optString("duration", "")).trim()

                val durationLabel = when {
                    durationMinutes > 0 -> {
                        val hours = durationMinutes / 60
                        if (hours > 0) "$hours Jam" else "$durationMinutes Menit"
                    }
                    durationRaw.isNotBlank() && !durationRaw.equals("null", ignoreCase = true) -> {
                        if (durationRaw.endsWith("Jam", ignoreCase = true) || durationRaw.equals("Full Day", ignoreCase = true)) {
                            durationRaw
                        } else {
                            val num = durationRaw.toDoubleOrNull()
                            if (num != null && num % 1.0 == 0.0) "${num.toInt()} Jam" else "$durationRaw Jam"
                        }
                    }
                    else -> "2 Jam"
                }

                val rawDesc = item.optString("description", "")
                val desc = if (rawDesc.equals("null", ignoreCase = true)) "" else rawDesc

                val formatter = NumberFormat.getCurrencyInstance(Locale("id", "ID")).apply {
                    maximumFractionDigits = 0
                }
                val priceText = formatter.format(price).replace("Rp", "Rp ")

                val isActive = when (val activeVal = item.opt("is_active")) {
                    is Boolean -> activeVal
                    is Number -> activeVal.toInt() != 0
                    is String -> activeVal.equals("true", true) || activeVal == "1" || activeVal.equals("aktif", true)
                    else -> true
                }

                tvName.text = name
                tvPriceDuration.text = "$priceText • $durationLabel"
                tvDesc.text = desc

                switchActive.setOnCheckedChangeListener(null)
                switchActive.isChecked = isActive
                switchActive.setOnCheckedChangeListener { _, checked ->
                    onToggleActive(item, checked)
                }

                if (isActive) {
                    tvStatus.text = "Aktif"
                    tvStatus.setBackgroundResource(R.drawable.bg_badge_active)
                    tvStatus.setTextColor(0xFF2563EB.toInt())
                } else {
                    tvStatus.text = "Nonaktif"
                    tvStatus.setBackgroundResource(R.drawable.bg_btn_edit_pill)
                    tvStatus.setTextColor(0xFF4B5563.toInt())
                }

                btnEdit.setOnClickListener { onEditClick(item) }
                btnDelete.setOnClickListener { onDeleteClick(item) }
            }
        }
    }
}

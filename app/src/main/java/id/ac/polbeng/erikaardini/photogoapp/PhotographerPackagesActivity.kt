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
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.Executors

class PhotographerPackagesActivity : AppCompatActivity() {

    companion object {
        private val BASE_API_URL = ApiClient.BASE_URL.removeSuffix("/")
        private val PACKAGES_URL = "$BASE_API_URL/photographer/packages"
        private val PHOTOGRAPHERS_URL = "$BASE_API_URL/photographers"
    }

    private var profileId: Int = -1
    private var userName: String = "Fotografer"
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private lateinit var tvSummary: TextView
    private lateinit var rvPackages: RecyclerView
    private lateinit var tvEmptyPackages: TextView
    private lateinit var adapter: PackagesAdapter
    private val packagesList = mutableListOf<JSONObject>()

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_photographer_packages)

        resolveProfileSession()

        tvSummary = findViewById(R.id.tvPackagesSummary)
        rvPackages = findViewById(R.id.rvPhotographerPackages)
        tvEmptyPackages = findViewById(R.id.tvEmptyPackages)

        adapter = PackagesAdapter(
            items = emptyList(),
            onEditClick = { item -> showPackageFormDialog(existingPackage = item) },
            onDeleteClick = { item -> confirmDeletePackage(item) },
            onToggleActive = { item, isChecked ->
                item.put("is_active", isChecked)
                updateSummaryOnly()
                rvPackages.post {
                    if (!isFinishing && !isDestroyed) {
                        adapter.notifyDataSetChanged()
                    }
                }
            }
        )
        rvPackages.layoutManager = LinearLayoutManager(this)
        rvPackages.adapter = adapter

        findViewById<ImageButton>(R.id.btnBackPackages)?.setOnClickListener {
            finish()
            overridePendingTransition(0, 0)
        }

        findViewById<MaterialButton>(R.id.btnCreatePackage)?.setOnClickListener {
            if (profileId <= 0) {
                Toast.makeText(this, "Profil fotografer tidak valid.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            showPackageFormDialog(existingPackage = null)
        }

        if (profileId > 0) {
            tvSummary.text = "Memuat paket... (ID: $profileId)"
            fetchPackages()
        } else {
            Toast.makeText(
                this,
                "Sesi profil fotografer tidak ditemukan. Silakan login ulang.",
                Toast.LENGTH_LONG
            ).show()
            renderPackages()
        }
    }

    override fun onResume() {
        super.onResume()
        overridePendingTransition(0, 0)
        resolveProfileSession()
        if (profileId > 0) {
            fetchPackages()
        } else {
            renderPackages()
        }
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
        val targetProfileId = profileId
        if (targetProfileId <= 0) return

        ioExecutor.execute {
            try {
                val url = URL("$PACKAGES_URL?profile_id=$targetProfileId")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Accept", "application/json")
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.let {
                    BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
                }.orEmpty()
                conn.disconnect()

                val parsed = mutableListOf<JSONObject>()
                if (code in 200..299 && body.isNotBlank()) {
                    val root = JSONObject(body)
                    val array: JSONArray? = when {
                        root.has("data") && root.opt("data") is JSONArray -> root.optJSONArray("data")
                        root.has("packages") && root.opt("packages") is JSONArray -> root.optJSONArray("packages")
                        root.optJSONObject("data")?.has("packages") == true ->
                            root.optJSONObject("data")?.optJSONArray("packages")
                        else -> null
                    }
                    if (array != null) {
                        for (i in 0 until array.length()) {
                            array.optJSONObject(i)?.let { parsed.add(it) }
                        }
                    }
                }

                runOnUiThread {
                    if (isFinishing || isDestroyed || targetProfileId != profileId) return@runOnUiThread
                    if (code in 200..299) {
                        packagesList.clear()
                        packagesList.addAll(parsed)
                        renderPackages()
                    } else {
                        Toast.makeText(
                            this,
                            parseErrorMessage(body, code),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(
                        this,
                        "Gagal memuat paket: ${e.localizedMessage}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun updateSummaryOnly() {
        val total = packagesList.size
        val activeCount = packagesList.count { item ->
            when (val activeVal = item.opt("is_active")) {
                is Boolean -> activeVal
                is Number -> activeVal.toInt() != 0
                is String -> activeVal.equals("true", true) || activeVal == "1" || activeVal.equals("aktif", true)
                else -> true
            }
        }
        tvSummary.text = "$total Paket Terdaftar • $activeCount Aktif (ID: $profileId)"
    }

    private fun renderPackages() {
        if (isFinishing || isDestroyed) return
        try {
            updateSummaryOnly()
            adapter.updateData(packagesList.toList())

            if (packagesList.isEmpty()) {
                rvPackages.visibility = View.GONE
                tvEmptyPackages.visibility = View.VISIBLE
            } else {
                rvPackages.visibility = View.VISIBLE
                tvEmptyPackages.visibility = View.GONE
            }
        } catch (e: Exception) {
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

        if (isEdit) {
            etName.setText(existingPackage.optString("package_name", ""))
            val rawPrice = existingPackage.optDouble("price", 0.0)
            if (rawPrice > 0.0) {
                etPrice.setText(rawPrice.toLong().toString())
            }
            etDescription.setText(existingPackage.optString("description", ""))

            val durationRaw = existingPackage.optString("duration_hours", existingPackage.optString("duration", ""))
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
            if (isEdit) {
                val packageId = existingPackage.optInt("id_package", existingPackage.optInt("id", -1))
                updatePackageRequest(packageId, name, price, durationHours, description)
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

    private fun parseErrorMessage(body: String, fallbackCode: Int): String {
        if (body.isBlank()) return "Gagal memproses paket ($fallbackCode)"
        return try {
            val json = JSONObject(body)
            val msg = json.optString("message", "").trim()
            val errorsObj = json.optJSONObject("errors")
            if (errorsObj != null) {
                val keys = errorsObj.keys()
                if (keys.hasNext()) {
                    val firstKey = keys.next()
                    val firstArr = errorsObj.optJSONArray(firstKey)
                    val detail = firstArr?.optString(0) ?: ""
                    if (detail.isNotBlank()) return "$msg: $detail"
                }
            }
            if (msg.isNotBlank()) "$msg ($fallbackCode)" else "Gagal memproses paket ($fallbackCode)"
        } catch (_: Exception) {
            "Gagal memproses paket ($fallbackCode)"
        }
    }

    private fun fetchRealPhotographerProfileId(): Int? {
        return try {
            val url = URL(PHOTOGRAPHERS_URL)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
            }.orEmpty()
            conn.disconnect()

            if (code !in 200..299 || body.isBlank()) return null
            val root = JSONObject(body)
            val arr = root.optJSONArray("data") ?: return null

            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val idProf = item.optInt("id_profile", -1)
                val name = item.optString("name", "").trim()
                if (idProf > 0 && name.equals(userName.trim(), ignoreCase = true)) {
                    return idProf
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun createPackageRequest(
        packageName: String,
        price: Double,
        durationHours: Double,
        description: String,
        isRetryAfterProfileSync: Boolean = false
    ) {
        ioExecutor.execute {
            try {
                val payload = JSONObject().apply {
                    put("profile_id", profileId)
                    put("id_profile", profileId)
                    put("package_name", packageName)
                    put("price", price)
                    put("duration_hours", durationHours)
                    put("description", description)
                    put("is_active", true)
                }.toString()

                val url = URL(PACKAGES_URL)
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Accept", "application/json")
                }

                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(payload)
                    writer.flush()
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.let {
                    BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
                }.orEmpty()
                conn.disconnect()

                val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()
                val ok = code in 200..299 && json.optBoolean("success", true)

                if (!ok && code == 422 && !isRetryAfterProfileSync && body.contains("id profile", ignoreCase = true)) {
                    val syncedId = fetchRealPhotographerProfileId()
                    if (syncedId != null && syncedId > 0 && syncedId != profileId) {
                        profileId = syncedId
                        SessionManager.savePhotographerSession(this, profileId, userName)
                        createPackageRequest(
                            packageName,
                            price,
                            durationHours,
                            description,
                            isRetryAfterProfileSync = true
                        )
                        return@execute
                    }
                }

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (ok) {
                        Toast.makeText(this, "Paket berhasil disimpan (ID: $profileId)", Toast.LENGTH_SHORT).show()
                        fetchPackages()
                    } else {
                        Toast.makeText(this, parseErrorMessage(body, code), Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(this, "Koneksi gagal: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun updatePackageRequest(
        packageId: Int,
        packageName: String,
        price: Double,
        durationHours: Double,
        description: String
    ) {
        if (packageId <= 0) {
            Toast.makeText(this, "ID paket tidak valid untuk diperbarui", Toast.LENGTH_SHORT).show()
            return
        }

        ioExecutor.execute {
            try {
                val payload = JSONObject().apply {
                    put("profile_id", profileId)
                    put("id_profile", profileId)
                    put("package_name", packageName)
                    put("price", price)
                    put("duration_hours", durationHours)
                    put("description", description)
                }.toString()

                val url = URL("$PACKAGES_URL/$packageId")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "PATCH"
                    doOutput = true
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Accept", "application/json")
                }

                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(payload)
                    writer.flush()
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.let {
                    BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
                }.orEmpty()
                conn.disconnect()

                val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()
                val ok = code in 200..299 && json.optBoolean("success", true)

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (ok) {
                        Toast.makeText(this, "Perubahan paket berhasil disimpan", Toast.LENGTH_SHORT).show()
                        fetchPackages()
                    } else {
                        Toast.makeText(this, parseErrorMessage(body, code), Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(this, "Koneksi gagal: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun confirmDeletePackage(item: JSONObject) {
        val packageId = item.optInt("id_package", item.optInt("id", -1))
        val name = item.optString("package_name", "paket ini")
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
        ioExecutor.execute {
            try {
                val url = URL("$PACKAGES_URL/$packageId")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Accept", "application/json")
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.let {
                    BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
                }.orEmpty()
                conn.disconnect()

                val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()
                val ok = code in 200..299 && json.optBoolean("success", true)

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (ok) {
                        Toast.makeText(this, "Paket berhasil dihapus", Toast.LENGTH_SHORT).show()
                        fetchPackages()
                    } else {
                        Toast.makeText(this, parseErrorMessage(body, code), Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(this, "Koneksi gagal: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ioExecutor.shutdown()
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
                val name = item.optString("package_name", "Paket Layanan")
                val price = item.optDouble("price", 0.0)
                val durationRaw = item.optString("duration_hours", item.optString("duration", "2")).trim()
                val durationLabel = if (
                    durationRaw.endsWith("Jam", ignoreCase = true) ||
                    durationRaw.equals("Full Day", ignoreCase = true)
                ) {
                    durationRaw
                } else {
                    val num = durationRaw.toDoubleOrNull()
                    if (num != null && num % 1.0 == 0.0) "${num.toInt()} Jam" else "$durationRaw Jam"
                }
                val desc = item.optString("description", "")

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
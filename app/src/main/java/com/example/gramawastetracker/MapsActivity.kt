package com.example.gramawastetracker

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.MediaPlayer
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.lifecycle.lifecycleScope
import com.example.gramawastetracker.databinding.ActivityMapsBinding
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.*
import com.google.maps.android.PolyUtil
import com.google.maps.android.SphericalUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import kotlin.math.pow
import kotlin.math.sqrt

class MapsActivity : AppCompatActivity(), OnMapReadyCallback {

    private lateinit var mMap: GoogleMap
    private lateinit var binding: ActivityMapsBinding
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var database: AppDatabase

    private var vehicleMarker: Marker? = null
    private var isTracking = false
    private var lastClickTime: Long = 0
    private var simulationJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null

    private val reportMarkers = mutableMapOf<Int, Marker>()
    private val reportStatuses = mutableMapOf<Int, String>()
    private var allReports: List<WasteReport> = emptyList()

    private var lockedTargetId: Int? = null
    private var isReturningToOffice = false
    private var currentPolyline: Polyline? = null

    private val bbmpOffice = LatLng(12.9654, 77.5871)
    private val googleMapsApiKey = BuildConfig.MAPS_API_KEY

    private val api: DirectionsApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://maps.googleapis.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(DirectionsApiService::class.java)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMapsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        database = AppDatabase.getDatabase(this)

        val mapFragment = supportFragmentManager.findFragmentById(R.id.map) as SupportMapFragment
        mapFragment.getMapAsync(this)

        binding.fabReport.setOnClickListener {
            if (!isFinishing) {
                Toast.makeText(this, getString(R.string.report_tap_instruction), Toast.LENGTH_LONG).show()
            }
        }

        binding.btnTrackVehicle.setOnClickListener { toggleVehicleTracking() }
        observeReports()
    }

    private fun observeReports() {
        lifecycleScope.launch {
            try {
                database.wasteReportDao().getAllReports().collectLatest { reports ->
                    allReports = reports
                    if (::mMap.isInitialized) updateMapMarkers(reports)
                }
            } catch (e: Exception) { Log.e("MapsActivity", "Error observing reports", e) }
        }
    }

    override fun onMapReady(googleMap: GoogleMap) {
        mMap = googleMap
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1)
            return
        }
        mMap.isMyLocationEnabled = true
        mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(bbmpOffice, 15f))

        mMap.setOnMarkerClickListener { marker ->
            if (isFinishing) return@setOnMarkerClickListener true
            try {
                if (marker.tag is Int) {
                    val reportId = marker.tag as Int
                    AlertDialog.Builder(this)
                        .setTitle("Waste Report #$reportId")
                        .setMessage("Mark this waste report as cleaned?")
                        .setPositiveButton("Cleaned") { _, _ -> updateReportStatus(reportId) }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            } catch (e: Exception) { Log.e("MapsActivity", "Marker click error", e) }
            true
        }

        mMap.setOnMapClickListener { latLng ->
            val currentTime = System.currentTimeMillis()
            if (currentTime - lastClickTime < 300) confirmReportAtLocation(latLng)
            lastClickTime = currentTime
        }

        mMap.setOnMapLongClickListener { latLng -> confirmReportAtLocation(latLng) }
        binding.tvInstruction.text = getString(R.string.instruction_double_tap)
    }

    private fun updateMapMarkers(reports: List<WasteReport>) {
        if (!::mMap.isInitialized) return
        try {
            val currentReportIds = reports.map { it.id }.toSet()
            val iterator = reportMarkers.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (entry.key !in currentReportIds) {
                    entry.value.remove()
                    iterator.remove()
                    reportStatuses.remove(entry.key)
                }
            }

            reports.forEach { report ->
                val pos = LatLng(report.latitude, report.longitude)
                val existingMarker = reportMarkers[report.id]
                val lastStatus = reportStatuses[report.id]

                if (existingMarker == null) {
                    val markerColor = if (report.status == "Cleaned") BitmapDescriptorFactory.HUE_GREEN else BitmapDescriptorFactory.HUE_RED
                    val marker = mMap.addMarker(MarkerOptions()
                        .position(pos)
                        .title("Report #${report.id}")
                        .snippet("Status: ${report.status}")
                        .icon(BitmapDescriptorFactory.defaultMarker(markerColor)))
                    marker?.let {
                        it.tag = report.id
                        reportMarkers[report.id] = it
                        reportStatuses[report.id] = report.status
                    }
                } else if (lastStatus != report.status) {
                    val markerColor = if (report.status == "Cleaned") BitmapDescriptorFactory.HUE_GREEN else BitmapDescriptorFactory.HUE_RED
                    existingMarker.setIcon(BitmapDescriptorFactory.defaultMarker(markerColor))
                    existingMarker.snippet = "Status: ${report.status}"
                    reportStatuses[report.id] = report.status
                }
            }
        } catch (e: Exception) { Log.e("MapsActivity", "Marker update error", e) }
    }

    private fun confirmReportAtLocation(latLng: LatLng) {
        if (isFinishing) return
        try {
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.report_waste_confirm_title))
                .setMessage(getString(R.string.report_waste_confirm_message))
                .setPositiveButton(getString(R.string.report_action)) { _, _ -> saveReport(latLng.latitude, latLng.longitude) }
                .setNegativeButton(getString(R.string.cancel_action), null)
                .show()
        } catch (e: Exception) { Log.e("MapsActivity", "Confirm dialog error", e) }
    }

    private fun updateReportStatus(id: Int) {
        lifecycleScope.launch { 
            try {
                withContext(Dispatchers.IO) { database.wasteReportDao().updateStatus(id, "Cleaned") }
                if (!isFinishing) Toast.makeText(this@MapsActivity, "Status Updated", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) { Log.e("MapsActivity", "Update status error", e) }
        }
    }

    private fun saveReport(lat: Double, lng: Double) {
        val report = WasteReport(latitude = lat, longitude = lng, timestamp = System.currentTimeMillis())
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { database.wasteReportDao().insertReport(report) }
                if (!isFinishing) Toast.makeText(this@MapsActivity, getString(R.string.waste_reported_toast), Toast.LENGTH_SHORT).show()
            } catch (e: Exception) { Log.e("MapsActivity", "Save report error", e) }
        }
    }

    private fun toggleVehicleTracking() {
        isTracking = !isTracking
        if (isTracking) {
            binding.btnTrackVehicle.text = getString(R.string.btn_stop_tracking)
            startWasteAudio()
            startVehicleSimulation()
        } else {
            binding.btnTrackVehicle.text = getString(R.string.btn_track_vehicle)
            binding.tvInstruction.text = getString(R.string.instruction_double_tap)
            stopWasteAudio()
            simulationJob?.cancel()
            simulationJob = null
            vehicleMarker?.remove()
            vehicleMarker = null
            currentPolyline?.remove()
            currentPolyline = null
            lockedTargetId = null
            isReturningToOffice = false
        }
    }

    private fun startWasteAudio() {
        try {
            if (mediaPlayer == null) {
                mediaPlayer = MediaPlayer.create(this, R.raw.waste_manager_audio)
                mediaPlayer?.isLooping = true
            }
            mediaPlayer?.start()
        } catch (e: Exception) { Log.e("MapsActivity", "Audio Error: ${e.message}") }
    }

    private fun stopWasteAudio() {
        try {
            mediaPlayer?.let { if (it.isPlaying) { it.pause(); it.seekTo(0) } }
        } catch (e: Exception) { Log.e("MapsActivity", "Stop audio error", e) }
    }

    @SuppressLint("MissingPermission")
    private fun startVehicleSimulation() {
        simulationJob?.cancel()
        simulationJob = lifecycleScope.launch {
            try {
                if (!::mMap.isInitialized) return@launch
                
                var currentPos = bbmpOffice
                if (vehicleMarker == null) {
                    val icon = getBitmapDescriptorFromVector(R.drawable.ic_municipal_van)
                    vehicleMarker = mMap.addMarker(MarkerOptions()
                        .position(currentPos)
                        .title("BBMP Collector")
                        .anchor(0.5f, 0.5f)
                        .flat(true)
                        .icon(icon))
                }
                
                mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(currentPos, 16f))
                delay(1000)

                var currentPath: List<LatLng>? = null
                var pathIndex = 0
                var lastCameraUpdate = 0L

                while (isTracking && isActive) {
                    if (!::mMap.isInitialized) break
                    
                    val pendingReports = allReports.filter { it.status == "Pending" }

                    if (!isTracking) break

                    if (isReturningToOffice && pendingReports.isNotEmpty()) {
                        isReturningToOffice = false
                        lockedTargetId = null
                        currentPath = null
                    }

                    val target: LatLng
                    val isOffice: Boolean
                    
                    if (isReturningToOffice) {
                        target = bbmpOffice
                        isOffice = true
                    } else {
                        val targetReport = pendingReports.find { it.id == lockedTargetId }
                            ?: pendingReports.minByOrNull { distanceBetween(currentPos, LatLng(it.latitude, it.longitude)) }
                        
                        if (targetReport != null) {
                            if (lockedTargetId != targetReport.id) {
                                lockedTargetId = targetReport.id
                                currentPath = null
                            }
                            target = LatLng(targetReport.latitude, targetReport.longitude)
                            isOffice = false
                        } else if (distanceBetween(currentPos, bbmpOffice) > 0.0003) {
                            isReturningToOffice = true
                            currentPath = null
                            continue
                        } else {
                            binding.tvInstruction.text = getString(R.string.vehicle_idle)
                            delay(2000)
                            continue
                        }
                    }

                    if (currentPath == null) {
                        currentPath = fetchPath(currentPos, target)
                        if (currentPath == null || currentPath!!.isEmpty()) {
                            delay(2000)
                            continue
                        }
                        pathIndex = 0
                        currentPolyline?.remove()
                        currentPolyline = mMap.addPolyline(PolylineOptions().addAll(currentPath!!)
                            .color(if (isOffice) Color.GRAY else Color.BLUE).width(12f))
                    }

                    val dist = distanceBetween(currentPos, target)
                    if (dist < 0.0004 || (currentPath != null && pathIndex >= currentPath!!.size)) {
                        currentPos = target
                        vehicleMarker?.position = currentPos
                        
                        if (isOffice) {
                            binding.tvInstruction.text = "At BBMP Office"
                            isReturningToOffice = false
                            delay(2000)
                        } else {
                            val rid = lockedTargetId ?: 0
                            if (rid != 0) {
                                binding.tvInstruction.text = getString(R.string.vehicle_cleaning, rid)
                                vehicleMarker?.showInfoWindow()
                                delay(5000)
                                if (!isTracking) break

                                try {
                                    withContext(Dispatchers.IO) {
                                        database.wasteReportDao().updateStatus(rid, "Cleaned")
                                    }
                                    allReports = allReports.map { if (it.id == rid) it.copy(status = "Cleaned") else it }
                                    if (!isFinishing) Toast.makeText(this@MapsActivity, "Report #$rid Cleaned", Toast.LENGTH_SHORT).show()
                                } catch (e: Exception) { Log.e("MapsActivity", "Status update failed", e) }
                            }
                            lockedTargetId = null
                        }
                        currentPath = null
                        currentPolyline?.remove()
                        currentPolyline = null
                    } else {
                        val next = currentPath!![pathIndex]
                        val heading = SphericalUtil.computeHeading(currentPos, next)
                        if (!heading.isNaN()) vehicleMarker?.rotation = heading.toFloat()
                        currentPos = next
                        vehicleMarker?.position = currentPos
                        pathIndex++
                        binding.tvInstruction.text = if (isOffice) "Returning..." else getString(R.string.vehicle_en_route, lockedTargetId ?: 0)
                        delay(350)
                    }

                    val now = System.currentTimeMillis()
                    if (now - lastCameraUpdate > 5000) {
                        mMap.animateCamera(CameraUpdateFactory.newLatLng(currentPos))
                        lastCameraUpdate = now
                    }
                }
            } catch (e: Exception) { 
                if (e !is kotlinx.coroutines.CancellationException) {
                    Log.e("MapsActivity", "Simulation Error", e)
                    isTracking = false
                    withContext(Dispatchers.Main) {
                        if (!isFinishing) {
                            binding.btnTrackVehicle.text = getString(R.string.btn_track_vehicle)
                            Toast.makeText(this@MapsActivity, "Simulation stopped", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    private suspend fun fetchPath(origin: LatLng, dest: LatLng): List<LatLng>? {
        return try {
            val response = api.getDirections("${origin.latitude},${origin.longitude}", "${dest.latitude},${dest.longitude}", googleMapsApiKey)
            val points = response.routes.firstOrNull()?.overview_polyline?.points
            if (points != null) PolyUtil.decode(points) else null
        } catch (e: Exception) { Log.e("MapsActivity", "Path failed", e); null }
    }

    private fun moveTowards(current: LatLng, target: LatLng, step: Double): LatLng {
        val heading = SphericalUtil.computeHeading(current, target)
        vehicleMarker?.rotation = heading.toFloat()
        if (distanceBetween(current, target) < step) return target
        return SphericalUtil.computeOffset(current, step * 100000, heading)
    }

    private fun distanceBetween(p1: LatLng, p2: LatLng): Double = sqrt((p1.latitude - p2.latitude).pow(2.0) + (p1.longitude - p2.longitude).pow(2.0))

    private fun getBitmapDescriptorFromVector(@DrawableRes vectorResId: Int): BitmapDescriptor? {
        val vectorDrawable = ContextCompat.getDrawable(this, vectorResId) ?: return null
        val bitmap = createBitmap(vectorDrawable.intrinsicWidth.coerceAtLeast(1), vectorDrawable.intrinsicHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        vectorDrawable.setBounds(0, 0, canvas.width, canvas.height)
        vectorDrawable.draw(canvas)
        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) recreate()
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            mediaPlayer?.release()
            mediaPlayer = null
            simulationJob?.cancel()
            simulationJob = null
        } catch (e: Exception) { Log.e("MapsActivity", "Destroy error", e) }
    }
}

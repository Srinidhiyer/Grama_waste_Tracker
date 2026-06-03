package com.example.gramawastetracker

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.gramawastetracker.ui.theme.GramaWasteTrackerTheme
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = AppDatabase.getDatabase(this)
        
        setContent {
            GramaWasteTrackerTheme {
                var currentScreen by remember { mutableStateOf("dashboard") }
                val reports by database.wasteReportDao().getAllReports().collectAsState(initial = emptyList())
                val scope = rememberCoroutineScope()
                val context = LocalContext.current
                val fusedLocationClient = remember { LocationServices.getFusedLocationProviderClient(context) }

                // Launcher for Camera
                val cameraLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.TakePicturePreview()
                ) { bitmap ->
                    if (bitmap != null) {
                        // Get location and save report
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                                if (location != null) {
                                    val imagePath = saveImageToInternalStorage(context, bitmap)
                                    val newReport = WasteReport(
                                        latitude = location.latitude,
                                        longitude = location.longitude,
                                        timestamp = System.currentTimeMillis(),
                                        imagePath = imagePath
                                    )
                                    scope.launch {
                                        // 1. Save locally
                                        database.wasteReportDao().insertReport(newReport)
                                        
                                        // 2. Sync with Node.js Backend
                                        try {
                                            val response = RetrofitClient.instance.uploadReport(newReport)
                                            if (response.isSuccessful) {
                                                Toast.makeText(context, "Synced with Server!", Toast.LENGTH_SHORT).show()
                                            }
                                        } catch (e: Exception) {
                                            // Failed sync, but data is safe in Room
                                        }

                                        Toast.makeText(context, "Waste Reported!", Toast.LENGTH_SHORT).show()
                                        startActivity(Intent(context, MapsActivity::class.java))
                                    }
                                } else {
                                    Toast.makeText(context, "Could not get location.", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { isGranted ->
                    if (isGranted) {
                        cameraLauncher.launch(null)
                    } else {
                        Toast.makeText(context, "Location permission denied", Toast.LENGTH_SHORT).show()
                    }
                }
                
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (currentScreen == "dashboard") {
                        DashboardScreen(
                            reports = reports,
                            onReportClick = {
                                startActivity(Intent(this, MapsActivity::class.java))
                            },
                            onViewReportsClick = {
                                currentScreen = "reports"
                            },
                            onAddImageClick = {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                                    cameraLauncher.launch(null)
                                } else {
                                    permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                                }
                            }
                        )
                    } else {
                        DashboardReportList(
                            reports = reports,
                            database = database,
                            onBack = { currentScreen = "dashboard" }
                        )
                    }
                }
            }
        }
    }

    private fun saveImageToInternalStorage(context: Context, bitmap: Bitmap): String {
        val fileName = "waste_${System.currentTimeMillis()}.jpg"
        val file = File(context.filesDir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        return file.absolutePath
    }
}

@Composable
fun DashboardScreen(
    reports: List<WasteReport>, 
    onReportClick: () -> Unit, 
    onViewReportsClick: () -> Unit,
    onAddImageClick: () -> Unit
) {
    val pendingCount = reports.count { it.status == "Pending" }
    val cleanedCount = reports.count { it.status == "Cleaned" }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.ic_village_bg_illustration),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
            alpha = 0.8f
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.4f),
                            Color.White.copy(alpha = 0.8f)
                        ),
                        startY = 400f
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Bottom
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.85f)),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Grama Waste Tracker",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color(0xFF1B5E20),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Clean Village, Happy Life",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color(0xFF2E7D32)
                    )
                    
                    HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), color = Color(0xFFA5D6A7))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StatCard("Pending", pendingCount.toString(), Color(0xFFD32F2F))
                        StatCard("Cleaned", cleanedCount.toString(), Color(0xFF388E3C))
                    }
                }
            }

            Button(
                onClick = onAddImageClick,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFB8C00)),
                elevation = ButtonDefaults.buttonElevation(4.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(12.dp))
                Text("Add Images (Auto Location)", fontSize = 16.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onReportClick,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                elevation = ButtonDefaults.buttonElevation(4.dp)
            ) {
                Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(12.dp))
                Text("Open Map to Report Waste", fontSize = 16.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            Button(
                onClick = onViewReportsClick,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                border = BorderStroke(2.dp, Brush.linearGradient(listOf(Color(0xFF4CAF50), Color(0xFF2E7D32)))),
                elevation = ButtonDefaults.buttonElevation(2.dp)
            ) {
                Text("View History", fontSize = 16.sp, color = Color(0xFF2E7D32), fontWeight = FontWeight.SemiBold)
            }
            
            Spacer(modifier = Modifier.height(30.dp))
        }
    }
}

@Composable
fun StatCard(label: String, count: String, color: Color) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = count, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = color)
        Text(text = label, fontSize = 14.sp, color = color.copy(alpha = 0.8f), fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardReportList(reports: List<WasteReport>, database: AppDatabase, onBack: () -> Unit) {
    val coroutineScope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Waste Reports History", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("Back", color = Color(0xFF2E7D32)) }
                }
            )
        }
    ) { padding ->
        if (reports.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("No reports filed yet.", color = Color.Gray)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
            ) {
                items(reports) { report ->
                    DashboardReportItem(
                        report = report,
                        onStatusToggle = {
                            val newStatus = if (report.status == "Cleaned") "Pending" else "Cleaned"
                            coroutineScope.launch {
                                database.wasteReportDao().updateStatus(report.id, newStatus)
                            }
                        },
                        onDelete = {
                            coroutineScope.launch {
                                database.wasteReportDao().deleteReport(report)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun DashboardReportItem(report: WasteReport, onStatusToggle: () -> Unit, onDelete: () -> Unit) {
    val dateFormat = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
    val dateString = dateFormat.format(Date(report.timestamp))

    Card(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(text = "Report #${report.id}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFD32F2F))
                }
            }
            Text(text = "Logged: $dateString", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            
            val lat = String.format(Locale.US, "%.4f", report.latitude)
            val lng = String.format(Locale.US, "%.4f", report.longitude)
            Text(text = "Location: $lat, $lng", style = MaterialTheme.typography.bodySmall, color = Color.Gray)

            Spacer(modifier = Modifier.height(12.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = if (report.status == "Cleaned") Color(0xFFE8F5E9) else Color(0xFFFFEBEE),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = report.status,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        color = if (report.status == "Cleaned") Color(0xFF388E3C) else Color(0xFFD32F2F),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Button(
                    onClick = onStatusToggle,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (report.status == "Cleaned") Color(0xFF757575) else Color(0xFF2E7D32)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (report.status == "Cleaned") "Re-open" else "Mark Cleaned", color = Color.White)
                }
            }
        }
    }
}

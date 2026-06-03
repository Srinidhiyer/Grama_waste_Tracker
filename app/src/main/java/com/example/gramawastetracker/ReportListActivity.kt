package com.example.gramawastetracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.gramawastetracker.ui.theme.GramaWasteTrackerTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class ReportListActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = AppDatabase.getDatabase(this)
        
        setContent {
            GramaWasteTrackerTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ReportListScreen(database)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportListScreen(database: AppDatabase) {
    val reports by database.wasteReportDao().getAllReports().collectAsState(initial = emptyList())
    val coroutineScope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Waste Reports") })
        }
    ) { padding ->
        if (reports.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Text("No reports found.")
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
            ) {
                items(reports) { report ->
                    ReportItem(
                        report = report,
                        onStatusToggle = {
                            val newStatus = if (report.status == "Cleaned") "Pending" else "Cleaned"
                            coroutineScope.launch {
                                database.wasteReportDao().updateStatus(report.id, newStatus)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun ReportItem(report: WasteReport, onStatusToggle: () -> Unit) {
    val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
    val dateString = dateFormat.format(Date(report.timestamp))

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = "Report ID: ${report.id}", style = MaterialTheme.typography.titleMedium)
            Text(text = "Time: $dateString", style = MaterialTheme.typography.bodySmall)
            Text(text = "Location: ${report.latitude}, ${report.longitude}", style = MaterialTheme.typography.bodySmall)
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Status: ${report.status}",
                    color = if (report.status == "Cleaned") Color(0xFF388E3C) else Color(0xFFD32F2F),
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(onClick = onStatusToggle) {
                    Text(if (report.status == "Cleaned") "Mark Pending" else "Mark Cleaned")
                }
            }
        }
    }
}

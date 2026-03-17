package com.example.aiattendance

import android.Manifest
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import kotlinx.coroutines.launch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import androidx.compose.ui.tooling.preview.Preview

// Data Models
data class Student(val id: String, val name: String, val rollNumber: String)
data class AttendanceRecord(val studentId: String, val timestamp: Long)

class MainActivity : ComponentActivity() {
    private lateinit var cameraExecutor: ExecutorService

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (!isGranted) {
            // Handle permission denied
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cameraExecutor = Executors.newSingleThreadExecutor()
        requestPermissionLauncher.launch(Manifest.permission.CAMERA)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF10B981))) {
                AttendanceApp()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}
@Preview(showBackground = true)
@Composable
fun AttendanceApp() {
    var currentScreen by remember { mutableStateOf("Dashboard") }
    val students = remember { mutableStateListOf(
        Student("1", "Alex Johnson", "CS101"),
        Student("2", "Sarah Williams", "CS102"),
        Student("3", "Michael Chen", "CS103")
    )}
    val attendanceRecords = remember { mutableStateListOf<AttendanceRecord>() }

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF141414)) {
                val items = listOf("Dashboard", "Scanner", "Students")
                val icons = listOf(Icons.Default.Dashboard, Icons.Default.Camera, Icons.Default.People)

                items.forEachIndexed { index, item ->
                    NavigationBarItem(
                        icon = { Icon(icons[index], contentDescription = item) },
                        label = { Text(item) },
                        selected = currentScreen == item,
                        onClick = { currentScreen = item }
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (currentScreen) {
                "Dashboard" -> DashboardScreen(students.size, attendanceRecords.size)
                "Scanner" -> AttendanceScanner(students) { newRecords ->
                    attendanceRecords.addAll(newRecords)
                }
                "Students" -> StudentListScreen(students)
            }
        }
    }
}

@Composable
fun DashboardScreen(studentCount: Int, recordCount: Int) {
    Column(modifier = Modifier.padding(24.dp)) {
        Text("AI Attendance Tracker", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(24.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatCard("Students", studentCount.toString(), Modifier.weight(1f))
            StatCard("Records", recordCount.toString(), Modifier.weight(1f))
        }
    }
}

@Composable
fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2A2A))) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label, color = Color.Gray, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun AttendanceScanner(students: List<Student>, onMarked: (List<AttendanceRecord>) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    var isProcessing by remember { mutableStateOf(false) }
    var detectedStudents by remember { mutableStateOf<List<Student>>(emptyList()) }

    // Initialize Gemini
    val generativeModel = remember {
        GenerativeModel(
            modelName = "gemini-1.5-flash",
            apiKey = "YOUR_GEMINI_API_KEY" // Replace with your key
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    val cameraProviderFuture = androidx.camera.lifecycle.ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }
                        val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                        try {
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(lifecycleOwner, cameraSelector, preview)
                        } catch (exc: Exception) {
                            Log.e("CameraX", "Use case binding failed", exc)
                        }
                    }, androidx.core.content.ContextCompat.getMainExecutor(ctx))
                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )

            if (isProcessing) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
        }

        Button(
            onClick = {
                coroutineScope.launch {
                    isProcessing = true
                    // In a real app, you'd capture a bitmap from the PreviewView here
                    // and send it to generativeModel.generateContent()
                    // For this example, we simulate a detection:
                    kotlinx.coroutines.delay(2000)
                    detectedStudents = listOf(students.random())
                    isProcessing = false
                }
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            enabled = !isProcessing
        ) {
            Text("SCAN ATTENDANCE")
        }

        if (detectedStudents.isNotEmpty()) {
            Button(
                onClick = {
                    val records = detectedStudents.map { AttendanceRecord(it.id, System.currentTimeMillis()) }
                    onMarked(records)
                    detectedStudents = emptyList()
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
            ) {
                Text("CONFIRM (${detectedStudents.size})")
            }
        }
    }
}

@Composable
fun StudentListScreen(students: List<Student>) {
    LazyColumn(modifier = Modifier.padding(16.dp)) {
        item {
            Text("Student Directory", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
        }
        items(students) { student ->
            ListItem(
                headlineContent = { Text(student.name, fontWeight = FontWeight.Bold) },
                supportingContent = { Text(student.rollNumber) },
                leadingContent = {
                    Surface(shape = androidx.compose.foundation.shape.CircleShape, color = Color.Gray, modifier = Modifier.size(40.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(student.name.take(1))
                        }
                    }
                }
            )
            HorizontalDivider(color = Color.DarkGray)
        }
    }
}

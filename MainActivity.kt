package com.focus.studyblocker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.focus.studyblocker.data.BlockSessionRepository
import com.focus.studyblocker.data.SessionState
import com.focus.studyblocker.service.AppMonitorService
import com.focus.studyblocker.util.PermissionUtils
import kotlinx.coroutines.launch

data class AppInfo(val label: String, val packageName: String)

class MainActivity : ComponentActivity() {

    private lateinit var repository: BlockSessionRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = BlockSessionRepository(applicationContext)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppRoot(repository = repository, activity = this)
                }
            }
        }
    }
}

@Composable
fun AppRoot(repository: BlockSessionRepository, activity: MainActivity) {
    val scope = rememberCoroutineScope()
    val sessionState by repository.sessionState.collectAsState(
        initial = SessionState(false, 0L, emptySet())
    )

    var installedApps by remember { mutableStateOf(listOf<AppInfo>()) }
    var selectedPackages by remember { mutableStateOf(setOf<String>()) }
    var durationMinutes by remember { mutableStateOf(60) }

    LaunchedEffect(Unit) {
        installedApps = getLaunchableApps(activity)
        selectedPackages = repository.getBlockedPackages()
    }

    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        Text("📚 وضع التركيز للدراسة", style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(12.dp))

        if (sessionState.isActive) {
            val remainingMinutes =
                ((sessionState.endTimeMillis - System.currentTimeMillis()) / 60000)
                    .coerceAtLeast(0)
            Text("الجلسة نشطة الآن — الوقت المتبقي تقريبًا: $remainingMinutes دقيقة")
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "التطبيقات التالية محظورة حتى انتهاء الجلسة:",
                style = MaterialTheme.typography.titleSmall
            )
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(installedApps.filter { sessionState.blockedPackages.contains(it.packageName) }) { app ->
                    Text(app.label, modifier = Modifier.padding(vertical = 4.dp))
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = {
                scope.launch {
                    repository.stopSession()
                    val stopIntent = Intent(activity, AppMonitorService::class.java).apply {
                        action = AppMonitorService.ACTION_STOP
                    }
                    activity.startService(stopIntent)
                }
            }) {
                Text("إنهاء الجلسة الآن")
            }
        } else {
            Text("مدة الجلسة: $durationMinutes دقيقة")
            Slider(
                value = durationMinutes.toFloat(),
                onValueChange = { durationMinutes = it.toInt() },
                valueRange = 5f..180f,
                steps = 34
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text("اختر التطبيقات المراد حظرها أثناء الدراسة:", style = MaterialTheme.typography.titleMedium)

            LazyColumn(modifier = Modifier.weight(1f)) {
                items(installedApps) { app ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Checkbox(
                            checked = selectedPackages.contains(app.packageName),
                            onCheckedChange = { checked ->
                                selectedPackages = if (checked) {
                                    selectedPackages + app.packageName
                                } else {
                                    selectedPackages - app.packageName
                                }
                            }
                        )
                        Text(app.label)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (!PermissionUtils.hasUsageAccess(activity)) {
                Button(onClick = {
                    activity.startActivity(PermissionUtils.requestUsageAccessIntent())
                }) { Text("الخطوة ١: منح إذن الوصول لبيانات الاستخدام") }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (!PermissionUtils.hasOverlayPermission(activity)) {
                Button(onClick = {
                    activity.startActivity(PermissionUtils.requestOverlayPermissionIntent(activity))
                }) { Text("الخطوة ٢: منح إذن الظهور فوق التطبيقات") }
                Spacer(modifier = Modifier.height(8.dp))
            }

            Button(
                onClick = {
                    scope.launch {
                        repository.setBlockedPackages(selectedPackages)
                        repository.startSession(durationMinutes)
                        activity.startForegroundService(
                            Intent(activity, AppMonitorService::class.java)
                        )
                    }
                },
                enabled = selectedPackages.isNotEmpty() &&
                        PermissionUtils.hasUsageAccess(activity) &&
                        PermissionUtils.hasOverlayPermission(activity)
            ) {
                Text("بدء جلسة الدراسة")
            }
        }
    }
}

/** يجلب قائمة التطبيقات القابلة للتشغيل فعليًا من الشاشة الرئيسية للجهاز. */
fun getLaunchableApps(activity: ComponentActivity): List<AppInfo> {
    val pm = activity.packageManager
    val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
    }
    return pm.queryIntentActivities(mainIntent, 0)
        .filter { it.activityInfo.packageName != activity.packageName }
        .map {
            AppInfo(
                label = it.loadLabel(pm).toString(),
                packageName = it.activityInfo.packageName
            )
        }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
}

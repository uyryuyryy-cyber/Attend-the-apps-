package com.focus.studyblocker.ui

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * نشاط بلا واجهة تشغيل عادية: يُطلق تلقائيًا من AppMonitorService عندما
 * يكتشف أن تطبيقًا محظورًا أصبح في المقدمة، ويغطيه بالكامل. الخروج منها
 * لا يعيد فتح التطبيق المحظور — فقط يعيد المستخدم إلى الشاشة الرئيسية.
 */
class BlockOverlayActivity : ComponentActivity() {

    companion object {
        const val EXTRA_REMAINING_MS = "extra_remaining_ms"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )

        val initialRemaining = intent.getLongExtra(EXTRA_REMAINING_MS, 0L)

        setContent {
            MaterialTheme {
                BlockScreen(initialRemaining) { goHome() }
            }
        }
    }

    override fun onBackPressed() {
        goHome()
    }

    private fun goHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }
}

@Composable
private fun BlockScreen(initialRemaining: Long, onGoHome: () -> Unit) {
    var remaining by remember { mutableStateOf(initialRemaining) }

    LaunchedEffect(Unit) {
        while (remaining > 0) {
            delay(1000)
            remaining -= 1000
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF1B2631)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "📚 وضع التركيز نشط",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "هذا التطبيق محظور مؤقتًا حتى تنتهي جلسة الدراسة",
                fontSize = 16.sp,
                color = Color(0xFFBDC3C7)
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = formatTime(remaining),
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF2ECC71)
            )
            Spacer(modifier = Modifier.height(32.dp))
            Button(onClick = onGoHome) {
                Text("العودة إلى الشاشة الرئيسية")
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "لإنهاء الجلسة قبل الوقت المحدد، افتح تطبيق \"وضع الدراسة\" نفسه.",
                fontSize = 12.sp,
                color = Color(0xFF7F8C8D)
            )
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%02d:%02d".format(m, s)
}

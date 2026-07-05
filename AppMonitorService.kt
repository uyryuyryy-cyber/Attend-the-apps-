package com.focus.studyblocker.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.focus.studyblocker.MainActivity
import com.focus.studyblocker.data.BlockSessionRepository
import com.focus.studyblocker.ui.BlockOverlayActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * خدمة تعمل في الخلفية طوال مدة جلسة الدراسة. كل ثانية تتحقق من:
 *   1) هل انتهى الوقت؟ إن نعم تُنهي الجلسة تلقائيًا.
 *   2) ما هو التطبيق الظاهر حاليًا على الشاشة؟ إن كان من ضمن القائمة
 *      المحظورة، تُطلق شاشة الحظر (BlockOverlayActivity) فورًا فوقه.
 *
 * ملاحظة هندسية: أندرويد لا يسمح لأي تطبيق بإغلاق تطبيق آخر (لأسباب أمنية
 * منذ إصدارات قديمة)، لذلك الأسلوب الصحيح والمُتّبع في تطبيقات الحجب
 * الاحترافية هو "التغطية الفورية" وليس "القتل"، وهو ما ينفذه هذا الكود.
 */
class AppMonitorService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private lateinit var repository: BlockSessionRepository
    private var monitorJob: Job? = null

    companion object {
        const val CHANNEL_ID = "study_blocker_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.focus.studyblocker.action.STOP"
    }

    override fun onCreate() {
        super.onCreate()
        repository = BlockSessionRepository(applicationContext)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopMonitoring()
            return START_NOT_STICKY
        }
        startMonitoring()
        return START_STICKY
    }

    private fun startMonitoring() {
        startForeground(NOTIFICATION_ID, buildNotification("جلسة التركيز نشطة"))

        if (monitorJob?.isActive == true) return

        monitorJob = serviceScope.launch {
            while (isActive) {
                val state = repository.getCurrentState()

                if (!state.isActive) {
                    stopMonitoring()
                    break
                }

                val remainingMs = state.endTimeMillis - System.currentTimeMillis()
                if (remainingMs <= 0) {
                    repository.stopSession()
                    stopMonitoring()
                    break
                }

                updateNotification(remainingMs)

                val foregroundPkg = getForegroundPackage()
                if (foregroundPkg != null &&
                    foregroundPkg != packageName &&
                    state.blockedPackages.contains(foregroundPkg)
                ) {
                    launchBlockOverlay(remainingMs)
                }

                delay(1000)
            }
        }
    }

    private fun stopMonitoring() {
        monitorJob?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** يستعلم عن آخر تطبيق انتقل إلى المقدمة خلال العشر ثوانٍ الأخيرة. */
    private fun getForegroundPackage(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val begin = end - 10_000
        val events = usm.queryEvents(begin, end)
        var lastPackage: String? = null
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                lastPackage = event.packageName
            }
        }
        return lastPackage
    }

    private fun launchBlockOverlay(remainingMs: Long) {
        val intent = Intent(this, BlockOverlayActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(BlockOverlayActivity.EXTRA_REMAINING_MS, remainingMs)
        }
        startActivity(intent)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "جلسة التركيز",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("وضع الدراسة")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun updateNotification(remainingMs: Long) {
        val minutes = (remainingMs / 60000).toInt()
        val seconds = ((remainingMs % 60000) / 1000).toInt()
        val text = "الوقت المتبقي: %02d:%02d".format(minutes, seconds)
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

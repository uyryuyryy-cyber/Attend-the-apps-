package com.focus.studyblocker.util

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.Settings

/**
 * أذونان لا يمكن طلبهما عبر مربع الحوار المعتاد للأذونات؛
 * يجب توجيه المستخدم إلى صفحة الإعدادات المخصصة لكل منهما.
 */
object PermissionUtils {

    /** إذن "الوصول لبيانات الاستخدام" — ضروري لمعرفة أي تطبيق ظاهر حاليًا. */
    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun requestUsageAccessIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)

    /** إذن "الظهور فوق التطبيقات الأخرى" — ضروري لعرض شاشة الحظر. */
    fun hasOverlayPermission(context: Context): Boolean =
        Settings.canDrawOverlays(context)

    fun requestOverlayPermissionIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
}

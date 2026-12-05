package com.aeonlab.toolkit.hooks.items.scheduledtask

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.Process

internal object ScheduledLocalActions {
    fun restart(context: Context, canceled: () -> Boolean, logger: (String, Throwable?) -> Unit): Boolean {
        return try {
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: return false
            val alarm = context.getSystemService(AlarmManager::class.java) ?: return false
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            val pending = PendingIntent.getActivity(
                context, 0x534354, launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarm.setAlarmClock(
                AlarmManager.AlarmClockInfo(System.currentTimeMillis() + 5000L, pending), pending
            )
            val posted = Handler(Looper.getMainLooper()).postDelayed({
                if (canceled()) {
                    alarm.cancel(pending)
                    pending.cancel()
                } else {
                    Process.killProcess(Process.myPid())
                }
            }, 1500L)
            if (!posted) {
                alarm.cancel(pending)
                pending.cancel()
            }
            posted
        } catch (e: Exception) {
            logger("定时任务安排微信重启失败，保留当前进程", e)
            false
        }
    }
}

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
                ?: error("无法解析微信启动入口：${context.packageName}")
            val alarm = context.getSystemService(AlarmManager::class.java) ?: error("系统闹钟服务不可用")
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            val pending = PendingIntent.getActivity(
                context, 0x534354, launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarm.setAlarmClock(
                AlarmManager.AlarmClockInfo(System.currentTimeMillis() + 5000L, pending), pending
            )
            com.aeonlab.toolkit.utils.HLog.i("[AeonLab:ScheduledTask] 微信重启闹钟已创建，5秒后启动")
            val posted = Handler(Looper.getMainLooper()).postDelayed({
                if (canceled()) {
                    com.aeonlab.toolkit.utils.HLog.i("[AeonLab:ScheduledTask] 重启已取消，保留当前进程")
                    alarm.cancel(pending)
                    pending.cancel()
                } else {
                    com.aeonlab.toolkit.utils.HLog.i("[AeonLab:ScheduledTask] 正在结束微信进程以重启")
                    Process.killProcess(Process.myPid())
                }
            }, 1500L)
            if (!posted) {
                logger("定时重启回调提交失败，保留当前进程", null)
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

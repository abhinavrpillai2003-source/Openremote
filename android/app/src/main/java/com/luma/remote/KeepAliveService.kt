package com.luma.remote

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/** Keeps the app process, and so the TV connection, alive while the app is in the background. */
class KeepAliveService:Service() {
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("connection","TV connection",NotificationManager.IMPORTANCE_LOW))
        val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
        val notification=Notification.Builder(this,"connection").setSmallIcon(R.drawable.ic_remote).setContentTitle("OpenRemote is running").setContentText("Keeping your TV connected").setContentIntent(open).setOngoing(true).build()
        if(Build.VERSION.SDK_INT>=29)startForeground(1,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        else startForeground(1,notification)
        return START_NOT_STICKY
    }
    override fun onTaskRemoved(rootIntent:Intent?) { stopSelf() }
}

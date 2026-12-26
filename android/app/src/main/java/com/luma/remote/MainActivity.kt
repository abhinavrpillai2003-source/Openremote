package com.luma.remote

import android.content.Intent
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider
import com.luma.remote.ui.OpenTVApp

class MainActivity:AppCompatActivity() {
    private lateinit var model:RemoteViewModel
    override fun onCreate(savedInstanceState:Bundle?) { super.onCreate(savedInstanceState); model=ViewModelProvider(this)[RemoteViewModel::class.java]; setContent { OpenTVApp(model) } }
    override fun onStart() { super.onStart(); runCatching { ContextCompat.startForegroundService(this,Intent(this,KeepAliveService::class.java)) }; if(::model.isInitialized)model.resume() }
    override fun onStop() { if(::model.isInitialized)model.pause(); super.onStop() }
}

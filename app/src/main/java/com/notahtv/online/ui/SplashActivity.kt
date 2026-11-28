package com.notahtv.online.ui

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.notahtv.online.config.DnsConfig
import com.notahtv.online.data.SessionManager
import com.notahtv.online.databinding.ActivitySplashBinding
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val session = SessionManager(this)

        lifecycleScope.launch {
            binding.tvSplashStatus.text = "Conectando aos servidores NOTAH..."
            DnsConfig.getActiveDnsList(forceRefresh = true)
            delay(900)

            val next = if (session.isLoggedIn()) {
                HomeActivity::class.java
            } else {
                LoginActivity::class.java
            }
            startActivity(Intent(this@SplashActivity, next))
            finish()
        }
    }
}

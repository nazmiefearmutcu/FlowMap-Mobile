package com.nazmiefearmutcu.flowmap.mobile

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.size
import androidx.core.app.NotificationManagerCompat
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.Reminder

/** The full-screen page of a ringing alarm, shown over the lock screen: Stop, snooze or open the chart. */
class AlarmActivity : ComponentActivity() {
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); show() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.init(applicationContext)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) } else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        show()
    }

    private fun show() {
        val id = intent.getIntExtra("id", 0)
        val title = intent.getStringExtra("title").orEmpty()
        val text = intent.getStringExtra("text").orEmpty()
        val symbol = intent.getStringExtra("symbol")
        fun stop() { NotificationManagerCompat.from(this).cancel(id); finish() }
        setContent {
            Column(Modifier.fillMaxSize().background(Color(0xFF05070D)).safeDrawingPadding().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
                Icon(Icons.Default.Alarm, null, tint = Color(0xFFF2D04B), modifier = Modifier.size(72.dp))
                Text(Fmt.timeMin(System.currentTimeMillis()), color = Color.White, fontSize = 56.sp, fontWeight = FontWeight.Bold)
                Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                if (text != title) Text(text, color = Color(0xFFB9C1D9), fontSize = 18.sp, textAlign = TextAlign.Center)
                Box(Modifier.fillMaxWidth().padding(top = 24.dp).clip(RoundedCornerShape(50)).background(Color(0xFFF6465D)).clickable { stop() }.padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
                    Text(tr("Stop", "Durdur"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = {
                    AppGraph.reminders.add(applicationContext, Reminder(System.currentTimeMillis(), System.currentTimeMillis() + 10 * 60_000L, text.ifBlank { title }, true))
                    stop()
                }) { Text(tr("Snooze 10 min", "10 dk ertele"), color = Color.White, fontSize = 18.sp) }
                if (symbol != null) TextButton(onClick = { startActivity(Intent(this@AlarmActivity, MainActivity::class.java).putExtra("open_symbol", symbol)); stop() }) { Text(tr("Open chart", "Grafiği aç"), color = Color(0xFF5AF5E3), fontSize = 18.sp) }
            }
        }
    }
}

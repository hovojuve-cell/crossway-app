package am.crossway.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/** Opened by the site (CrossWay → Ещё → «Уведомления на телефоне»): keeps the sign-in and starts the background check. */
class SetupActivity : ComponentActivity() {

    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> show(ok) }
    private lateinit var title: TextView
    private lateinit var body: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (24 * resources.displayMetrics.density).toInt()
        title = TextView(this).apply { textSize = 22f; setTypeface(typeface, Typeface.BOLD); setTextColor(0xFF0B0F18.toInt()) }
        body = TextView(this).apply { textSize = 16f; setTextColor(0xFF4A5363.toInt()); setPadding(0, pad / 2, 0, pad) }
        val back = Button(this).apply {
            text = "Вернуться в CrossWay"; setTextColor(0xFFFFFFFF.toInt()); isAllCaps = false; textSize = 16f
            background = GradientDrawable().apply { setColor(0xFF1E5EFF.toInt()); cornerRadius = 100f }
            setOnClickListener { finish() }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(pad, pad, pad, pad)
            setBackgroundColor(0xFFFFFFFF.toInt()); addView(title); addView(body); addView(back)
        })
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    private fun handle(i: Intent?) {
        val u = i?.data
        if (u == null) { show(null); return }
        if (u.getQueryParameter("off") == "1") {
            Prefs.clear(this); BookingWorker.cancel(this)
            title.text = "Уведомления выключены"; body.text = "Этот телефон больше не будет сообщать о новых бронях."; return
        }
        val rt = u.getQueryParameter("rt").orEmpty()
        if (rt.isEmpty()) { show(null); return }
        Prefs.save(this, rt, u.getQueryParameter("e").orEmpty())
        BookingWorker.channel(this); BookingWorker.start(this); BookingWorker.checkNow(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else show(true)
    }

    private fun show(ok: Boolean?) {
        val on = Prefs.token(this).isNotEmpty()
        when {
            !on -> { title.text = "Уведомления не включены"; body.text = "Откройте CrossWay, войдите и нажмите Ещё → «Уведомления на телефоне»." }
            ok == false -> { title.text = "Разрешите уведомления"; body.text = "Android запретил уведомления для CrossWay. Включите их: Настройки → Приложения → CrossWay → Уведомления." }
            else -> { title.text = "Уведомления включены ✓"; body.text = "Примерно раз в 15 минут телефон проверяет новые брони" +
                (Prefs.email(this).takeIf { it.isNotEmpty() }?.let { " ($it)" } ?: "") + " и сообщает о них, даже когда CrossWay закрыт." }
        }
    }
}

package am.crossway.app

import android.content.Context

/** What the app keeps on the phone: the staff sign-in handed over by the site and the time of the last booking seen. */
object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("cw", Context.MODE_PRIVATE)
    fun token(c: Context): String = p(c).getString("rt", "") ?: ""
    fun email(c: Context): String = p(c).getString("email", "") ?: ""
    fun lastSeen(c: Context): String = p(c).getString("last", "") ?: ""
    fun save(c: Context, rt: String, email: String) = p(c).edit().putString("rt", rt).putString("email", email).apply()
    fun setLast(c: Context, last: String) = p(c).edit().putString("last", last).apply()
    fun clear(c: Context) = p(c).edit().clear().apply()
}

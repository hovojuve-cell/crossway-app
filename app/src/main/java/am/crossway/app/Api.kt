package am.crossway.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Firebase over plain HTTPS: the same public web key as crossway.am; what may be read is decided by the database rules. */
object Api {
    const val KEY = "AIzaSyAW_A3MtBJlrO_VxXxAwKb3sKzBGIgqw4Y"
    private const val DB = "https://firestore.googleapis.com/v1/projects/crossway-d8440/databases/(default)/documents"

    class Expired : Exception("sign-in expired")

    private fun call(url: String, body: String?, contentType: String, auth: String? = null): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 20000
        auth?.let { c.setRequestProperty("Authorization", "Bearer $it") }
        if (body != null) {
            c.requestMethod = "POST"; c.doOutput = true
            c.setRequestProperty("Content-Type", contentType)
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        c.disconnect()
        return code to text
    }

    /** a fresh one-hour key from the long-lived sign-in */
    fun idToken(refresh: String): String {
        val (code, text) = call("https://securetoken.googleapis.com/v1/token?key=$KEY",
            "grant_type=refresh_token&refresh_token=" + java.net.URLEncoder.encode(refresh, "UTF-8"),
            "application/x-www-form-urlencoded")
        if (code == 400 || code == 401 || code == 403) throw Expired()
        if (code !in 200..299) throw Exception("token $code")
        return JSONObject(text).getString("id_token")
    }

    data class Booking(val id: String, val name: String, val car: String, val from: String, val to: String,
                       val total: Double, val createdAt: String, val onRequest: Boolean)

    /** booking lists that changed after [since]; only the new requests in them */
    fun newBookings(id: String, since: String): List<Booking> {
        val q = JSONObject().put("structuredQuery", JSONObject()
            .put("from", JSONArray().put(JSONObject().put("collectionId", "bookings")))
            .put("where", JSONObject().put("fieldFilter", JSONObject()
                .put("field", JSONObject().put("fieldPath", "updatedAt"))
                .put("op", "GREATER_THAN")
                .put("value", JSONObject().put("stringValue", since)))))
        val (code, text) = call("$DB:runQuery", q.toString(), "application/json", id)
        if (code == 401 || code == 403) throw Expired()
        if (code !in 200..299) throw Exception("query $code")
        val out = mutableListOf<Booking>()
        val arr = JSONArray(text)
        for (i in 0 until arr.length()) {
            val doc = arr.getJSONObject(i).optJSONObject("document") ?: continue
            val list = doc.optJSONObject("fields")?.optJSONObject("list")?.optJSONObject("arrayValue")?.optJSONArray("values") ?: continue
            for (j in 0 until list.length()) {
                val f = list.getJSONObject(j).optJSONObject("mapValue")?.optJSONObject("fields") ?: continue
                fun s(k: String) = f.optJSONObject(k)?.optString("stringValue", "") ?: ""
                fun n(k: String): Double { val o = f.optJSONObject(k) ?: return 0.0
                    return o.optString("integerValue", "").toDoubleOrNull() ?: o.optDouble("doubleValue", 0.0) }
                val created = s("createdAt")
                if (s("status") != "new" || created <= since) continue
                out += Booking(s("id"), s("name"), s("carName"), s("from"), s("to"), n("total"), created,
                    f.optJSONObject("onRequest")?.optBoolean("booleanValue", false) ?: false)
            }
        }
        return out.sortedBy { it.createdAt }
    }

    /** the site's base currency sign ($ or ֏), public */
    fun currency(): String = try {
        val (code, text) = call("$DB/config/main?key=$KEY&mask.fieldPaths=currency", null, "")
        if (code in 200..299) JSONObject(text).optJSONObject("fields")?.optJSONObject("currency")?.optString("stringValue", "$") ?: "$" else "$"
    } catch (e: Exception) { "$" }
}

package app.zadaniya
import android.app.*
import android.app.admin.DeviceAdminReceiver
import android.content.*
import org.json.*
import java.util.Calendar

data class Task(val id: Int, val name: String, val h: Int, val m: Int, val skip: Boolean, val proof: Int)
val PROOFS = arrayOf("Фото лица", "Фото еды", "Любое новое фото")

object Store {
    private fun prefs(c: Context) = c.getSharedPreferences("s", 0)
    fun load(c: Context): List<Task> {
        val a = JSONArray(prefs(c).getString("t", "[]"))
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            Task(it.getInt("id"), it.getString("n"), it.getInt("h"), it.getInt("m"), it.getBoolean("s"), it.getInt("p"))
        }
    }
    fun save(c: Context, list: List<Task>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("n", it.name).put("h", it.h).put("m", it.m).put("s", it.skip).put("p", it.proof)) }
        prefs(c).edit().putString("t", a.toString()).apply()
    }
    private fun intent(c: Context, id: Int) = PendingIntent.getBroadcast(c, id,
        Intent(c, Alarm::class.java).putExtra("id", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    fun schedule(c: Context, t: Task) {
        val at = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, t.h); set(Calendar.MINUTE, t.m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DATE, 1)
        }.timeInMillis
        val p = intent(c, t.id)
        c.getSystemService(AlarmManager::class.java).setAlarmClock(AlarmManager.AlarmClockInfo(at, p), p)
    }
    fun cancel(c: Context, id: Int) = c.getSystemService(AlarmManager::class.java).cancel(intent(c, id))
}

class Alarm : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val t = Store.load(c).find { it.id == i.getIntExtra("id", -1) } ?: return
        Store.schedule(c, t)
        c.startActivity(Intent(c, Lock::class.java).putExtra("id", t.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
class Boot : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Store.load(c).forEach { Store.schedule(c, it) } }
}
class Admin : DeviceAdminReceiver()

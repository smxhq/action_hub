package dev.actionhub

import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import java.io.File
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@Entity
data class Entry(@PrimaryKey val id:String, val type:String, val title:String,
    val created:Long=System.currentTimeMillis(), val duration:Long=0, val folder:String="",
    val star:Boolean=false, val marks:String="", val body:String="")
@Dao
interface Catalog {
    @Query("SELECT * FROM Entry ORDER BY created DESC") fun all():Flow<List<Entry>>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun save(item:Entry)
    @Delete suspend fun remove(item:Entry)
}
@Database(entities=[Entry::class],version=1)
abstract class Library:RoomDatabase() { abstract fun catalog():Catalog }

val Context.hub get() = applicationContext as Hub
inline fun <reified T> Context.system():T = requireNotNull(getSystemService(T::class.java))
fun Context.granted(permission:String) = checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED
fun Context.tell(message:String) = Toast.makeText(this,message,Toast.LENGTH_SHORT).show()
private val Context.settings by preferencesDataStore("shortcuts")
const val LIVE="controls"
const val ALERT="actions"

class Hub:Application() {
    val scope = CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    val config = MutableStateFlow<Config?>(null)
    val catalog by lazy { Room.databaseBuilder(this,Library::class.java,"library.db").build().catalog() }
    val media get() = File(filesDir,"media").apply { mkdirs() }
    val dispatcher by lazy { ActionDispatcher(this) }
    val keys=MutableStateFlow<Keys?>(null)
    val observed=MutableStateFlow("No volume keys received yet")
    var foreground:String?=null
    var visible:MainActivity?=null
    val c get() = config.value ?: Config()
    override fun onCreate() {
        super.onCreate()
        filesDir.listFiles()?.filter { it.extension=="aac" }?.forEach { finalizeNote(it) }
        system<NotificationManager>().apply {
            createNotificationChannel(NotificationChannel(LIVE,"Active sessions",NotificationManager.IMPORTANCE_LOW))
            createNotificationChannel(NotificationChannel(ALERT,"Shortcut requests and battery",NotificationManager.IMPORTANCE_DEFAULT))
        }
        scope.launch {
            settings.data.catch { if(it is IOException) { tell("Could not load shortcuts"); emit(emptyPreferences()) } else throw it }
                .collect { data ->
                    config.value=Config(data.asMap().entries.associate { it.key.name to it.value.toString() })
                    keys.value?.refresh()
                }
        }
    }
    fun put(k:String,v:Any,after:()->Unit={}) {
        scope.launch {
            try { settings.edit { it[stringPreferencesKey(k)]=v.toString() }; after() }
            catch(e:IOException) { tell("Could not save changes") }
        }
    }
    fun save(e:Entry) { scope.launch { catalog.save(e) } }
    fun state():Device {
        val b=system<BatteryManager>()
        return Device(system<PowerManager>().isInteractive,system<KeyguardManager>().isDeviceLocked,
            b.isCharging,b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0,100),c.profile,foreground)
    }
}
fun Context.canNotify(channel:String=LIVE) = NotificationManagerCompat.from(this).areNotificationsEnabled() &&
    system<NotificationManager>().getNotificationChannel(channel)?.importance!=NotificationManager.IMPORTANCE_NONE
fun Context.route(action:Action,arg:String="") = Intent(this,RouteActivity::class.java)
    .putExtra("action",action.name).putExtra("arg",arg)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
fun Context.pending(action:Action,arg:String=""):PendingIntent = PendingIntent.getActivity(this,
    31*action.ordinal+arg.hashCode(),route(action,arg),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
fun Context.live(title:String,detail:String,open:Action) = NotificationCompat.Builder(this,LIVE)
    .setSmallIcon(R.drawable.bolt).setContentTitle(title).setContentText(detail)
    .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(pending(open))
    .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
fun Service.command(cmd:String) = PendingIntent.getService(this,cmd.hashCode(),
    Intent(this,javaClass).setAction(cmd),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

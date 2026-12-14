package dev.actionhub

import android.app.Service
import android.content.*
import android.hardware.*
import android.os.SystemClock
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

fun Trigger.sensor()=if(this==Trigger.TWIST) Sensor.TYPE_GYROSCOPE else Sensor.TYPE_ACCELEROMETER
class MotionService:Service(),SensorEventListener {
    companion object {
        val running=MutableStateFlow(false)
        val feedback=MutableStateFlow("Waiting for motion")
        var test:Trigger?=null
    }
    private val manager by lazy { system<SensorManager>() }
    private var watcher:Job?=null
    private var near=false
    private var detector:Motions?=null
    override fun onBind(i:Intent?)=null
    override fun onStartCommand(i:Intent?,flags:Int,startId:Int):Int {
        if(i?.action=="end" || !canNotify()) { stopSelf(); return START_NOT_STICKY }
        startForeground(33,live("Motion shortcuts","Listening for your selected gestures",Action.MENU)
            .addAction(0,"Stop",command("end")).build())
        watcher?.cancel()
        watcher=hub.scope.launch {
            hub.config.filterNotNull().collect { c ->
                manager.unregisterListener(this@MotionService)
                near=false
                val active=c.rules.filter { (t,r)->t.motion && r.active }.keys
                detector=Motions(c.rules) { t ->
                    feedback.value=t.label+" • "+android.text.format.DateFormat.format("HH:mm:ss",System.currentTimeMillis())
                    if(test==null) hub.dispatcher.trigger(t)
                }
                fun register(type:Int):Boolean {
                    val s=manager.getDefaultSensor(type) ?: return false
                    return manager.registerListener(this@MotionService,s,if(type==Sensor.TYPE_PROXIMITY) 200000 else 25000)
                }
                running.value=active.map { it.sensor() }.distinct().map(::register).any { it }
                if(!running.value) { tell("Enable a gesture with an available sensor"); stopSelf() }
                else if(!c.on("ignorePocket")) register(Sensor.TYPE_PROXIMITY)
            }
        }
        return START_NOT_STICKY
    }
    override fun onSensorChanged(e:SensorEvent) {
        val ms=e.timestamp/1_000_000
        val v=e.values
        if(e.sensor.type==Sensor.TYPE_PROXIMITY) {
            near=v[0]<minOf(5f,e.sensor.maximumRange)
            detector?.block(ms)
        } else if(!near) when(e.sensor.type) {
            Sensor.TYPE_GYROSCOPE -> detector?.gyro(ms,v[1].toDouble())
            Sensor.TYPE_ACCELEROMETER -> detector?.accel(ms,v[0].toDouble(),v[1].toDouble(),v[2].toDouble())
        }
    }
    override fun onAccuracyChanged(s:Sensor?,accuracy:Int) {}
    override fun onDestroy() {
        watcher?.cancel(); manager.unregisterListener(this); running.value=false; super.onDestroy()
    }
}

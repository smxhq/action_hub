package dev.actionhub

import android.app.*
import android.content.*
import android.hardware.display.*
import android.media.*
import android.media.projection.*
import android.os.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

class DisplayCapture:Service() {
    companion object { val running=MutableStateFlow(false) }
    private var projection:MediaProjection?=null
    private var display:VirtualDisplay?=null
    private var writer:MediaRecorder?=null
    private var video:File?=null
    private var started=0L
    private val callback=object:MediaProjection.Callback() { override fun onStop() { finish() } }
    override fun onBind(i:Intent?)=null
    @Suppress("DEPRECATION")
    override fun onStartCommand(i:Intent?,flags:Int,startId:Int):Int {
        if(i?.action=="end") { finish(); return START_NOT_STICKY }
        if(running.value) return START_NOT_STICKY
        try {
            startForeground(34,live("Recording screen","Video only • tap Stop to save",Action.LIBRARY)
                .addAction(0,"Stop",command("end")).build())
            val data=i!!.getParcelableExtra<Intent>("data")!!
            val p=system<MediaProjectionManager>().getMediaProjection(Activity.RESULT_OK,data)!!
            projection=p
            p.registerCallback(callback,Handler(mainLooper))
            val dm=resources.displayMetrics
            val scale=minOf(1f,1280f/maxOf(dm.widthPixels,dm.heightPixels))
            val w=(dm.widthPixels*scale).toInt()/2*2
            val h=(dm.heightPixels*scale).toInt()/2*2
            val file=File(hub.media,"${System.currentTimeMillis()}.mp4")
            video=file
            val r=recorder()
            writer=r
            r.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            r.setVideoSize(w,h); r.setVideoFrameRate(30); r.setVideoEncodingBitRate(5000000)
            r.setOutputFile(file)
            r.setOnErrorListener { _,_,_->finish() }
            r.prepare()
            display=p.createVirtualDisplay("Hub",w,h,dm.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,r.surface,null,null)
            r.start(); started=SystemClock.elapsedRealtime(); running.value=true
        } catch(e:Exception) { tell("Screen capture unavailable"); finish() }
        return START_NOT_STICKY
    }
    private fun finish() {
        projection?.unregisterCallback(callback)
        val saved=runCatching { writer!!.stop() }.isSuccess
        display?.release(); writer?.release(); projection?.stop()
        video?.let {
            if(saved) hub.save(Entry(it.name,"video","Screen recording",duration=SystemClock.elapsedRealtime()-started))
            else it.delete()
        }
        video=null; projection=null; writer=null; display=null
        running.value=false; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }
    override fun onDestroy() { if(writer!=null) finish(); super.onDestroy() }
}

package dev.actionhub

import android.Manifest
import android.app.*
import android.content.*
import android.media.*
import android.os.*
import java.io.*
import java.nio.ByteBuffer
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

fun duration(ms:Long) = "%02d:%02d".format(ms/60000,ms/1000%60)
fun date(ms:Long)=DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(Date(ms))
data class Session(val active:Boolean=false,val paused:Boolean=false,val ms:Long=0,
    val peaks:List<Float> = emptyList(),val marks:List<Long> = emptyList())

@Suppress("DEPRECATION")
fun Context.recorder() = if(Build.VERSION.SDK_INT>=31) MediaRecorder(this) else MediaRecorder()

/** Record self-contained ADTS frames first. Even an abrupt kill can leave a playable prefix. */
class Voice:Service() {
    companion object { val state=MutableStateFlow(Session()) }
    private var writer:MediaRecorder?=null
    private var raw:File?=null
    private var since=0L
    private var previous=0L
    private val main=Handler(Looper.getMainLooper())
    private fun elapsed()=previous+if(state.value.paused) 0 else SystemClock.elapsedRealtime()-since
    private val sample=object:Runnable {
        override fun run() {
            val r=writer ?: return
            if(!canNotify() || !granted(Manifest.permission.RECORD_AUDIO)) { finish(); return }
            val s=state.value
            if(!s.paused) state.value=s.copy(ms=elapsed(),peaks=(s.peaks+runCatching {
                (r.maxAmplitude/32767f).coerceIn(0f,1f)
            }.getOrDefault(0f)).takeLast(80))
            main.postDelayed(this,100)
        }
    }
    override fun onBind(i:Intent?)=null
    override fun onStartCommand(i:Intent?,flags:Int,startId:Int):Int {
        val cmd=i?.action
        try {
            val s=state.value
            when {
                cmd=="STOP" -> finish()
                cmd=="PAUSE" && s.active -> {
                    if(s.paused) { writer!!.resume(); since=SystemClock.elapsedRealtime() }
                    else { previous=elapsed(); writer!!.pause() }
                    state.value=s.copy(paused=!s.paused,ms=previous); notifySession()
                }
                cmd=="MARK" && s.active -> {
                    state.value=s.copy(marks=s.marks+elapsed()); notifySession()
                }
                cmd=="begin" && !s.active && canNotify() && granted(Manifest.permission.RECORD_AUDIO) -> {
                    if(system<AudioManager>().mode!=AudioManager.MODE_NORMAL) error("Audio is busy")
                    state.value=Session(true,marks=if(i.getBooleanExtra("mark",false)) listOf(0L) else emptyList())
                    notifySession()
                    val f=File(filesDir,"${System.currentTimeMillis()}.aac")
                    raw=f
                    val r=recorder()
                    writer=r
                    r.setAudioSource(MediaRecorder.AudioSource.MIC)
                    r.setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
                    r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    r.setAudioChannels(1); r.setAudioSamplingRate(44100); r.setAudioEncodingBitRate(96000)
                    r.setOutputFile(f)
                    r.setOnErrorListener { _,_,_-> tell("Recording interrupted"); finish() }
                    r.prepare(); r.start()
                    since=SystemClock.elapsedRealtime(); previous=0; main.post(sample)
                }
                !s.active -> stopSelf()
            }
        } catch(e:Exception) { tell("Cannot continue • check microphone and storage"); finish() }
        return START_NOT_STICKY
    }
    private fun notifySession() {
        val s=state.value
        startForeground(31,live(if(s.paused) "Voice note paused" else "Recording voice note",
            "Microphone • ${s.marks.size} bookmarks",Action.LIBRARY)
            .setSmallIcon(R.drawable.mic)
            .addAction(0,if(s.paused) "Resume" else "Pause",command("PAUSE"))
            .addAction(0,"Bookmark",command("MARK")).addAction(0,"Stop",command("STOP")).build())
    }
    private fun finish() {
        main.removeCallbacks(sample)
        val r=writer
        writer=null
        val marks=state.value.marks
        state.value=Session()
        runCatching { r?.stop() }; runCatching { r?.release() }
        raw?.let { hub.finalizeNote(it,marks) }; raw=null
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }
    override fun onDestroy() { if(writer!=null) finish(); super.onDestroy() }
}

fun Hub.finalizeNote(raw:File,marks:List<Long> = emptyList()) {
    scope.launch(Dispatchers.IO) {
        val created=raw.nameWithoutExtension.toLongOrNull() ?: return@launch
        val out=File(media,"$created.m4a")
        val result=runCatching {
            val ms=wrapAac(raw,out)
            catalog.save(Entry(out.name,"voice","Voice note · "+date(created),created,ms,marks=marks.joinToString(",")))
            raw.delete()
        }
        if(result.isFailure) withContext(Dispatchers.Main) {
            if(raw.length()<8) raw.delete()
            tell("Incomplete audio • check available space")
        }
    }
}

/** Copy complete ADTS packets without a second lossy encode. Extract the actual codec profile and rate. */
fun wrapAac(input:File,out:File):Long {
    val rates=intArrayOf(96000,88200,64000,48000,44100,32000,24000,22050,16000,12000,11025,8000,7350)
    val mux=MediaMuxer(out.path,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    var track=-1
    var frames=0L
    var rate=44100
    try {
        DataInputStream(input.inputStream().buffered()).use { stream ->
            val packet=ByteArray(8192)
            val info=MediaCodec.BufferInfo()
            while(stream.available()>=7) {
                stream.readFully(packet,0,7)
                fun u(i:Int)=packet[i].toInt() and 255
                if(u(0)!=255 || u(1) and 240 !=240) break
                val size=((u(3) and 3) shl 11) or (u(4) shl 3) or (u(5) shr 5)
                val offset=if(u(1) and 1==0) 9 else 7
                if(size<=offset || stream.available()<size-7) break
                stream.readFully(packet,7,size-7)
                if(track<0) {
                    val freq=(u(2) shr 2) and 15
                    rate=rates[freq]
                    val channels=((u(2) and 1) shl 2) or (u(3) shr 6)
                    val config=(((u(2) shr 6)+1) shl 11) or (freq shl 7) or (channels shl 3)
                    val format=MediaFormat.createAudioFormat("audio/mp4a-latm",rate,channels)
                    format.setByteBuffer("csd-0",ByteBuffer.wrap(byteArrayOf((config shr 8).toByte(),config.toByte())))
                    track=mux.addTrack(format); mux.start()
                }
                info.set(offset,size-offset,frames*1024000000L/rate,MediaCodec.BUFFER_FLAG_KEY_FRAME)
                mux.writeSampleData(track,ByteBuffer.wrap(packet),info)
                frames++
            }
        }
        check(frames>0)
        mux.stop()
        return frames*1024000L/rate
    } finally { mux.release() }
}

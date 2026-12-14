package dev.actionhub

import android.content.Intent
import android.media.*
import android.os.*
import android.speech.*
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import java.io.File
import kotlinx.coroutines.*

/** Decodes only the selected interval. No network recognizer fallback. */
private fun decodeClip(file:File,from:Long):Pair<Int,ByteArray> {
    val extractor=MediaExtractor()
    val pcm=java.io.ByteArrayOutputStream()
    var codec:MediaCodec?=null
    try {
        extractor.setDataSource(file.path)
        extractor.selectTrack(0)
        extractor.seekTo(from*1000,MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        val format=extractor.getTrackFormat(0)
        val rate=format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        check(format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)==1)
        val decoder=MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec=decoder
        decoder.configure(format,null,null,0);decoder.start()
        val info=MediaCodec.BufferInfo()
        var end=false
        val timeout=SystemClock.elapsedRealtime()+15000
        while(SystemClock.elapsedRealtime()<timeout) {
            if(!end) {
                val input=decoder.dequeueInputBuffer(5000)
                if(input>=0) {
                    val time=extractor.sampleTime
                    val n=extractor.readSampleData(decoder.getInputBuffer(input)!!,0)
                    end=n<0 || time>=(from+15000)*1000
                    if(end) decoder.queueInputBuffer(input,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    else {decoder.queueInputBuffer(input,0,n,time,0);extractor.advance()}
                }
            }
            val output=decoder.dequeueOutputBuffer(info,5000)
            if(output>=0) {
                if(info.size>0) {
                    val bytes=ByteArray(info.size)
                    decoder.getOutputBuffer(output)!!.get(bytes)
                    pcm.write(bytes)
                }
                decoder.releaseOutputBuffer(output,false)
                if(info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0) break
            }
        }
        check(pcm.size()>0)
        return rate to pcm.toByteArray()
    } finally {codec?.release();extractor.release()}
}

@Composable fun MainActivity.Transcribe(e:Entry,append:(String)->Unit) {
    if(Build.VERSION.SDK_INT<33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
        Hint("Local file transcription requires Android 13 and an on-device recognizer. Add a transcript manually above.")
        return
    }
    LocalSpeech(e,append)
}
@RequiresApi(33)
@Composable private fun MainActivity.LocalSpeech(e:Entry,append:(String)->Unit) {
    val scope=rememberCoroutineScope()
    var result by remember {mutableStateOf("")}
    var languages by remember {mutableStateOf(listOf<String>())}
    var lang by remember {mutableStateOf("")}
    var from by remember {mutableLongStateOf(0)}
    var working by remember {mutableStateOf(false)}
    val engine=remember {SpeechRecognizer.createOnDeviceSpeechRecognizer(this)}
    val pipe=remember {mutableListOf<ParcelFileDescriptor>()}
    fun close() { pipe.forEach {runCatching {it.close()}};pipe.clear();working=false }
    fun request()=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    DisposableEffect(Unit) {
        engine.checkRecognitionSupport(request(),mainExecutor,object:RecognitionSupportCallback {
            override fun onSupportResult(r:RecognitionSupport) {
                languages=r.installedOnDeviceLanguages.sortedBy { if(it.startsWith("en") || it.startsWith("hi")) 0 else 1 }
                lang=languages.firstOrNull().orEmpty()
                if(lang.isBlank()) result="No installed speech models reported."
            }
            override fun onError(code:Int) {result="Cannot verify local models on this phone."}
        })
        onDispose {engine.cancel();engine.destroy();close()}
    }
    Hint("Local transcription • experimental, 15 seconds per segment. Save edits to keep results.")
    Hint(result)
    if(lang.isNotEmpty() && !working) {
        Choices(languages,lang) {lang=it}
        OutlinedButton({
            prompt=Prompt("Transcribe local audio?","Android will receive this segment through its on-device recognizer. Some engines ignore file input and may activate the microphone. Check the result before saving.","Continue") {
                working=true
                scope.launch {
                    try {
                        val (rate,data)=withContext(Dispatchers.IO) {decodeClip(File(hub.media,e.id),from)}
                        val (reader,writer)=ParcelFileDescriptor.createPipe()
                        pipe.add(reader);pipe.add(writer)
                        engine.setRecognitionListener(object:RecognitionListener {
                            override fun onResults(bundle:Bundle) {
                                val words=bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                                if(!words.isNullOrBlank()) {
                                    append("["+duration(from)+"] "+words)
                                    from=if(from+15000<e.duration) from+15000 else 0
                                }
                                close()
                            }
                            override fun onError(code:Int) {result="Speech unavailable or unclear ($code)";close()}
                            override fun onReadyForSpeech(p:Bundle?) {}
                            override fun onBeginningOfSpeech() {}
                            override fun onRmsChanged(n:Float) {}
                            override fun onBufferReceived(b:ByteArray?) {}
                            override fun onEndOfSpeech() {}
                            override fun onPartialResults(p:Bundle?) {}
                            override fun onEvent(i:Int,p:Bundle?) {}
                        })
                        engine.startListening(request().putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE,reader)
                            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE,rate)
                            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT,1)
                            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING,AudioFormat.ENCODING_PCM_16BIT)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE,lang))
                        withContext(Dispatchers.IO) {runCatching { ParcelFileDescriptor.AutoCloseOutputStream(writer).use {it.write(data)} }}
                    } catch(e:Exception) {result="Audio source unavailable";close()}
                }
            }
        }) {Text("Transcribe from "+duration(from))}
        if(from+15000<e.duration) TextButton({from+=15000}) {Text("Skip 15 seconds")}
    } else if(working) TextButton({engine.cancel();close()}) {Text("Cancel transcription")}
}

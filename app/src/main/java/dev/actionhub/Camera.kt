package dev.actionhub

import androidx.compose.runtime.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import android.os.Build
import android.content.Intent
import kotlinx.coroutines.*

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import java.io.File
import java.util.UUID

fun MainActivity.bitmap(uri:Uri):Bitmap {
    val source=ImageDecoder.createSource(contentResolver,uri)
    return ImageDecoder.decodeBitmap(source) {decoder,info,_ ->
        decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSampleSize((maxOf(info.size.width,info.size.height)/1600.0).let {kotlin.math.ceil(it).toInt().coerceAtLeast(1)})
    }
}
@Composable fun MainActivity.CameraPage(mode:Page) {
    val preview=remember {PreviewView(this).apply { implementationMode=PreviewView.ImplementationMode.PERFORMANCE }}
    val capture=remember {ImageCapture.Builder().build()}
    var ready by remember {mutableStateOf(false)}
    var busy by remember {mutableStateOf(false)}
    var problem by remember {mutableStateOf("")}
    val code=mode==Page.Scan
    DisposableEffect(mode) {
        var active=true
        var camera:ProcessCameraProvider?=null
        val future=ProcessCameraProvider.getInstance(this@CameraPage)
        future.addListener({
            if(active) runCatching {
                val provider=future.get()
                camera=provider
                val lens=if(mode==Page.Selfie) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val stream=Preview.Builder().setTargetFrameRate(android.util.Range(15,30)).build().apply {surfaceProvider=preview.surfaceProvider}
                provider.bindToLifecycle(this@CameraPage,lens,stream,capture)
                ready=true
            }.onFailure {problem="Camera unavailable • check lens and camera access"}
        },mainExecutor)
        onDispose {active=false;camera?.unbindAll()}
    }
    AndroidView({preview},Modifier.fillMaxWidth().aspectRatio(.85f).clip(round))
    if(problem.isNotBlank()) Hint(problem)
    if(!ready && problem.isEmpty()) CircularProgressIndicator()
    Button({
        busy=true
        val out=File(if(code) cacheDir else hub.media,"${UUID.randomUUID()}.jpg")
        capture.takePicture(ImageCapture.OutputFileOptions.Builder(out).build(),mainExecutor,object:ImageCapture.OnImageSavedCallback {
            override fun onError(exc:ImageCaptureException) {busy=false;problem="Could not take photo";out.delete()}
            override fun onImageSaved(result:ImageCapture.OutputFileResults) {
                lifecycleScope.launch {
                    if(code) {
                        val decoded=withContext(Dispatchers.IO) {
                            try {
                                val b=bitmap(Uri.fromFile(out))
                                val rgb=IntArray(b.width*b.height)
                                b.getPixels(rgb,0,b.width,0,0,b.width,b.height)
                                val src=RGBLuminanceSource(b.width,b.height,rgb)
                                MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(src)),mapOf(DecodeHintType.TRY_HARDER to true)).text
                            } catch(e:Exception) {null} finally {out.delete()}
                        }
                        if(decoded!=null) {
                            hub.save(Entry(UUID.randomUUID().toString(),"code","Scanned code",body=decoded))
                            go(Page.Shelf)
                        } else problem="No code detected. Centre the code and try again."
                    } else {
                        hub.save(Entry(out.name,"image",if(mode==Page.Document) "Document" else "Photo",folder=if(mode==Page.Document) "Documents" else "Camera"))
                        tell("Saved in Recordings")
                    }
                    busy=false
                }
            }
        })
    },enabled=ready && !busy,modifier=Modifier.fillMaxWidth()) {Text(if(busy) "Processing…" else if(code) "Read QR or barcode" else "Capture")}
    Hint(if(code) "Decoded locally and saved to your shelf. Links never open automatically." else "Photos and document images are stored privately in the library.")
}

@Composable fun MainActivity.ImageEditor() {
    var source by remember {mutableStateOf<Bitmap?>(null)}
    var trim by remember {mutableIntStateOf(0)}
    val lines=remember {mutableStateListOf<Pair<Offset,Offset>>()}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {uri ->
        if(uri!=null) lifecycleScope.launch {
            source=withContext(Dispatchers.IO) {runCatching {bitmap(uri)}.getOrNull()}
            lines.clear();trim=0
            if(source==null) tell("Unable to read image")
        }
    }
    Button({picker.launch("image/*")}) {Text("Choose image")}
    source?.let { original ->
        val img=remember(source,trim) {
            val x=original.width*trim/100;val y=original.height*trim/100
            Bitmap.createBitmap(original,x,y,original.width-2*x,original.height-2*y)
        }
        Box(Modifier.fillMaxWidth().aspectRatio(img.width.toFloat()/img.height)) {
            Image(img.asImageBitmap(),"Selected image",Modifier.fillMaxSize())
            Canvas(Modifier.matchParentSize().pointerInput(img) {
                detectDragGestures {p,_ ->
                    fun point(v:Offset)=Offset(v.x/size.width,v.y/size.height)
                    lines.add(point(p.previousPosition) to point(p.position))
                }
            }) {
                fun point(v:Offset)=Offset(v.x*size.width,v.y*size.height)
                lines.forEach {drawLine(Color.Red,point(it.first),point(it.second),size.width*.008f,StrokeCap.Round)}
            }
        }
        Range("Centre crop",trim,0,40,"%") {trim=it;lines.clear()}
        Hint("Draw to annotate. Changing the crop clears your marks.")
        TextButton({lines.clear()}) {Text("Clear marks")}
        Button({
            val marks=lines.toList()
            lifecycleScope.launch {
                val out=File(hub.media,"${UUID.randomUUID()}.jpg")
                val ok=withContext(Dispatchers.IO) {runCatching {
                    val result=img.copy(Bitmap.Config.ARGB_8888,true)
                    val canvas=android.graphics.Canvas(result)
                    val paint=android.graphics.Paint().apply {color=android.graphics.Color.RED;strokeWidth=img.width*.008f;strokeCap=android.graphics.Paint.Cap.ROUND}
                    marks.forEach { (a,b)->canvas.drawLine(a.x*img.width,a.y*img.height,b.x*img.width,b.y*img.height,paint) }
                    out.outputStream().use { check(result.compress(Bitmap.CompressFormat.JPEG,94,it)) }
                }.isSuccess}
                if(ok) {hub.save(Entry(out.name,"image","Edited image"));go(Page.Library)} else tell("Could not save image")
            }
        }) { Text("Save a copy") }
    }
}

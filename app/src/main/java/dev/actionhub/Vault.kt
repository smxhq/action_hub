package dev.actionhub

import android.hardware.biometrics.BiometricPrompt
import android.os.*
import android.security.keystore.*
import androidx.lifecycle.lifecycleScope
import java.io.*
import java.security.KeyStore
import java.util.UUID
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.*
import org.json.JSONObject

private const val ALIAS="ActionHub.v1"
private const val LIMIT=16*1024*1024
private fun MainActivity.authenticate(file:File?,use:suspend (Cipher)->Unit) {
    try {
        val store=KeyStore.getInstance("AndroidKeyStore").apply {load(null)}
        if(!store.containsAlias(ALIAS) && file==null) {
            val gen=KeyGenerator.getInstance("AES","AndroidKeyStore")
            gen.init(KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setUserAuthenticationRequired(true).setKeySize(256).build())
            gen.generateKey()
        }
        val key=store.getKey(ALIAS,null)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        if(file==null) cipher.init(Cipher.ENCRYPT_MODE,key)
        else {
            val iv=ByteArray(12)
            DataInputStream(file.inputStream()).use {it.readFully(iv)}
            cipher.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,iv))
        }
        val signal=CancellationSignal()
        val prompt=BiometricPrompt.Builder(this).setTitle(if(file==null)"Move to vault" else "Restore to library")
            .setNegativeButton("Cancel",mainExecutor) {_,_->signal.cancel()}.build()
        prompt.authenticate(BiometricPrompt.CryptoObject(cipher),signal,mainExecutor,object:BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationError(code:Int,msg:CharSequence) { tell(msg.toString()) }
            override fun onAuthenticationSucceeded(r:BiometricPrompt.AuthenticationResult) {
                hub.scope.launch {
                    try {
                        withContext(Dispatchers.IO) { use(r.cryptoObject!!.cipher!!) }
                        selected=null; revision++;tell("Moved successfully")
                    } catch(e:Exception) {tell("Move failed. Check storage and biometric settings.")}
                }
            }
        })
    } catch(e:Exception) {tell("Vault unavailable. Check strong biometrics and key enrolment.")}
}
fun MainActivity.vault(e:Entry) {
    val src=File(hub.media,e.id)
    if(src.length()>LIMIT) { tell("Vault limit is 16 MiB per item");return }
    prompt=Prompt("Move to private vault?","Changing biometrics or losing the device key can permanently prevent access. The ordinary copy will be removed.","Authenticate") {
        authenticate(null) { cipher ->
            val json=JSONObject().put("id",e.id).put("type",e.type).put("title",e.title).put("created",e.created)
                .put("duration",e.duration).put("folder",e.folder).put("star",e.star).put("marks",e.marks).put("body",e.body).toString().toByteArray()
            val bytes=ByteArrayOutputStream()
            DataOutputStream(bytes).use { dest ->
                dest.writeInt(json.size);dest.write(json)
                if(src.isFile) src.inputStream().use {it.copyTo(dest)}
            }
            val tmp=File(filesDir,"${UUID.randomUUID()}.partial")
            check(cipher.iv.size==12)
            FileOutputStream(tmp).use {it.write(cipher.iv);it.write(cipher.doFinal(bytes.toByteArray()));it.fd.sync()}
            check(tmp.renameTo(File(filesDir,tmp.nameWithoutExtension+".vault")))
            if(src.isFile) check(src.delete())
            hub.catalog.remove(e)
        }
    }
}
fun MainActivity.restore(file:File) {
    authenticate(file) { cipher ->
        val raw=file.readBytes()
        val data=DataInputStream(cipher.doFinal(raw,12,raw.size-12).inputStream())
        val meta=ByteArray(data.readInt())
        data.readFully(meta)
        val o=JSONObject(String(meta))
        val e=Entry(o.getString("id"),o.getString("type"),o.getString("title"),o.getLong("created"),
            o.getLong("duration"),o.getString("folder"),o.getBoolean("star"),o.getString("marks"),o.getString("body"))
        if(data.available()>0) File(hub.media,e.id).outputStream().use {data.copyTo(it)}
        hub.catalog.save(e)
        check(file.delete())
    }
}

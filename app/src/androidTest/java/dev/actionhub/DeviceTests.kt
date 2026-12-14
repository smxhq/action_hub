package dev.actionhub

import android.Manifest
import android.app.*
import android.content.Intent
import android.media.*
import android.os.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith
import java.io.File

/** Run on a disposable test device. The microphone test needs an explicit grant. */
@RunWith(AndroidJUnit4::class)
class DeviceTests {
    private val h get()=ApplicationProvider.getApplicationContext<Hub>()
    @Test fun dataStoreAndDatabase()=runBlocking {
        val value=Rule(Action.WEB,"https://example.org",cooldown=2100).encode()
        h.put("testRule",value)
        withTimeout(60000) { h.config.filterNotNull().first { it["testRule"]==value } }
        val row=Entry("test-item","note","Storage test",body="Test body")
        h.catalog.save(row)
        assertTrue(h.catalog.all().first().contains(row))
        h.catalog.remove(row)
        assertFalse(h.catalog.all().first().contains(row))
    }

    @Test fun disclosureDefaultsAndServiceMetadata() {
        val pm=h.packageManager
        val info=pm.getServiceInfo(android.content.ComponentName(h,Keys::class.java),android.content.pm.PackageManager.GET_META_DATA)
        assertEquals(Manifest.permission.BIND_ACCESSIBILITY_SERVICE,info.permission)
        assertNull(pm.getPackageInfo(h.packageName,android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions?.find { it==Manifest.permission.INTERNET })
        for(tile in listOf(ActionTile::class.java,RecordTile::class.java)) {
            assertEquals(Manifest.permission.BIND_QUICK_SETTINGS_TILE,pm.getServiceInfo(android.content.ComponentName(h,tile),0).permission)
        }
        assertFalse(Config().on("consent"))
    }

    @Test fun ruleDispatchOnAndroid()=runBlocking {
        val initial=h.config.filterNotNull().first()
        val binding=Rule(Action.MENU, cooldown=1500)
        h.put(Trigger.UU.name,binding.encode())
        try {
            val actual=withTimeout(60000) {h.config.filterNotNull().first {it[Trigger.UU]==binding}}
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                val fired=mutableListOf<Trigger>()
                val volume=mutableListOf<Int>()
                val handler=Buttons({ t -> fired.add(t);h.dispatcher.trigger(t) },volume::add)
                val eligible=h.dispatcher.keys()
                val config=actual.copy(values=actual.values+("custom" to "true"))
                assertTrue(handler.down('U',0,config,eligible))
                assertTrue(handler.up('U',40))
                assertTrue(handler.down('U',90,config,eligible))
                assertTrue(handler.up('U',120))
                handler.tick(1000)
                assertEquals(listOf(Trigger.UU),fired)
                assertTrue(volume.isEmpty())
                assertFalse(h.dispatcher.keys().contains(Trigger.UU))
                h.system<NotificationManager>().cancel(200+Action.MENU.ordinal)
            }
        } finally {
            h.put(Trigger.UU.name,initial[Trigger.UU].encode())
        }
    }

    @Test fun recordingLifecycleAndRecovery() {
        assumeTrue(h.granted(Manifest.permission.RECORD_AUDIO) && h.canNotify())
        val inst=InstrumentationRegistry.getInstrumentation()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val start=System.currentTimeMillis()
            scenario.onActivity { it.accept(Action.RECORD) }
            fun until(check:()->Boolean) {
                val end=SystemClock.elapsedRealtime()+90000
                while(!check() && SystemClock.elapsedRealtime()<end) Thread.sleep(200)
                assertTrue(check())
            }
            try {
                until { Voice.state.value.ms>4000 && h.filesDir.listFiles()!!.any {it.extension=="aac" && it.length()>4096} }
                val notice=h.system<NotificationManager>().activeNotifications.first { it.id==31 }.notification
                assertTrue(notice.flags and Notification.FLAG_ONGOING_EVENT!=0)
                assertTrue(notice.actions.any {it.title=="Stop"})
                if(InstrumentationRegistry.getArguments().getString("sleepTest")=="true") {
                    // Explicitly enabled on a disposable emulator. Keep the device locked if it has a PIN.
                    val system=inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
                    fun key(value:String) {
                        ParcelFileDescriptor.AutoCloseInputStream(system.executeShellCommand("input keyevent $value")).use { it.readBytes() }
                    }
                    val power=h.system<PowerManager>()
                    val audio=h.filesDir.listFiles()!!.first {it.extension=="aac"}
                    try {
                        key("KEYCODE_SLEEP")
                        until { !power.isInteractive }
                        val bytes=audio.length()
                        Thread.sleep(5000)
                        until { audio.length()>bytes && Voice.state.value.active }
                        assertFalse("Display woke during recording",power.isInteractive)
                        assertTrue(h.system<NotificationManager>().activeNotifications.any {it.id==31})
                        android.util.Log.i("ActionHubTest","Screen off, AAC bytes grew from $bytes to " + audio.length())
                    } finally {key("KEYCODE_WAKEUP")}
                    until { power.isInteractive }
                }
                inst.runOnMainSync { h.dispatcher.run(Action.MARK); h.dispatcher.run(Action.PAUSE) }
                until { Voice.state.value.paused && Voice.state.value.marks.size==1 }
                inst.runOnMainSync { h.dispatcher.run(Action.PAUSE) }
                until { !Voice.state.value.paused && Voice.state.value.ms>7800 }
                val saved=h.filesDir.listFiles()!!.first {it.extension=="aac"}
                val copy=File(h.cacheDir,"interrupted.aac")
                saved.copyTo(copy,true)
                inst.runOnMainSync { h.dispatcher.run(Action.STOP) }
                val row=runBlocking { withTimeout(90000) {h.catalog.all().map { list -> list.firstOrNull {it.type=="voice" && it.created>=start} }.filterNotNull().first()} }
                assertTrue(row.duration>0 && row.marks.isNotEmpty())
                val source=File(h.media,row.id)
                java.io.RandomAccessFile(copy,"rw").use {it.setLength(it.length()-3)}
                val restored=File(h.cacheDir,"recovered.m4a")
                assertTrue("Recover complete packets before truncated end",wrapAac(copy,restored)>0)
                val recovered=MediaPlayer()
                try {
                    recovered.setDataSource(restored.path)
                    recovered.prepare()
                    assertTrue("Recovered audio missing",recovered.duration>0)
                } finally { recovered.release() }
                copy.delete();restored.delete()
                val player=MediaPlayer()
                try {
                    player.setDataSource(source.path);player.prepare()
                    assertTrue("File duration must be positive",player.duration>0)
                    player.start()
                    until { player.currentPosition>0 }
                } finally {player.release()}
                runBlocking {h.catalog.remove(row)};source.delete()
            } finally {h.stopService(Intent(h,Voice::class.java))}
        }
    }
}

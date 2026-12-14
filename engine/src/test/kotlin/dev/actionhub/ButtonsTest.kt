package dev.actionhub

import org.junit.Assert.*
import org.junit.Test
import dev.actionhub.Trigger.*

class ButtonsTest {
    private val got=mutableListOf<Trigger>()
    private val steps=mutableListOf<Int>()
    private var accept=true
    private val b=Buttons({got+=it;accept},steps::add)
    private var options=setOf(U,UU,UUU,D,DD,DDD,UD,DU,UH,DH,BOTH)
    private var c=Config(mapOf("custom" to "true","gap" to "260","hold" to "520"))
    private fun down(k:Char,n:Long)=b.down(k,n,c,options)
    private fun tap(k:Char,n:Long) { assertEquals(down(k,n),b.up(k,n+30)) }
    @Test fun singlesWaitForLongerPrefix() {
        tap('U',0); b.tick(289); assertTrue(got.isEmpty()); b.tick(290); assertEquals(listOf(U),got)
    }
    @Test fun doublesAndTriplesBothDirections() {
        for(k in "UD") {
            tap(k,0); tap(k,289); b.tick(600)
            for(i in 1L..3) tap(k,700+i*100)
        }
        assertEquals(listOf(UU,UUU,DD,DDD),got)
    }
    @Test fun lateSecondTapSplits() { tap('D',0); tap('D',291); b.tick(700); assertEquals(listOf(D,D),got) }
    @Test fun sequences() { tap('U',0); tap('D',80); tap('D',500); tap('U',600); assertEquals(listOf(UD,DU),got) }
    @Test fun holdFiresOnce() {
        down('D',0); b.tick(519); assertTrue(got.isEmpty()); b.tick(520)
        b.down('D',700,c,options,true); b.up('D',800); assertEquals(listOf(DH),got); assertTrue(steps.isEmpty())
    }
    @Test fun chordWinsAndReleasesDoNotLeak() {
        down('D',0); down('U',80); b.tick(1000); assertTrue(b.up('D',1100)); assertTrue(b.up('U',1300))
        assertEquals(listOf(BOTH),got); assertTrue(steps.isEmpty())
    }
    @Test fun nativeModeNeverConsumes() {
        c=Config(); assertFalse(down('U',0)); assertFalse(b.up('U',20)); b.tick(900)
        assertEquals(listOf(U),got); assertTrue(steps.isEmpty())
    }
    @Test fun missedTripleRestoresTwoStepsAndOtherKeyIsNative() {
        options=setOf(UUU); tap('U',0); tap('U',100); b.tick(600)
        assertFalse(down('D',650)); assertFalse(b.up('D',680)); assertEquals(listOf(1,1),steps)
    }
    @Test fun failedDispatchAndCancellation() {
        accept=false; options=setOf(D); tap('D',0); down('D',80); b.up('D',100,true)
        assertEquals(listOf(-1),steps)
    }
    @Test fun repeatOnUnassignedHold() {
        options=setOf(DD,BOTH); down('D',0); b.tick(520); b.down('D',680,c,options,true)
        b.up('D',700); assertEquals(listOf(-1,-1),steps)
    }
    @Test fun resetsAndIgnoresOrphanRepeats() {
        down('U',0); b.reset(); b.tick(600); assertFalse(b.down('U',700,c,options,true)); assertTrue(got.isEmpty())
    }
    @Test fun ruleRoundTrip() {
        val r=Rule(Action.WEB,"https://host/a|b",true,1,1,2,40,"Normal",setOf("example.app"),800,23)
        assertEquals(r,Config(mapOf("DU" to r.encode()))[DU])
        assertFalse(Rule.decode("corrupt").active)
    }
    @Test fun dispatcherConditionsAndCooldownOnlyOnSuccess() {
        val d=Device(true,false,true,60,"Normal","allowed")
        val rule=Rule(Action.LIGHT,screen=1,lock=2,charge=1,min=50,profile="Normal",except=setOf("blocked"),cooldown=500)
        val g=DispatchGate()
        for(x in listOf(d.copy(locked=true),d.copy(charging=false),d.copy(percent=20),d.copy(profile="Sleep"),
            d.copy(foreground="blocked"),d.copy(foreground=null),d.copy(awake=false)))
            assertFalse(g.allowed(U,rule,x,0))
        assertFalse(g.dispatch(U,rule,d,0){_,_->false})
        assertTrue(g.dispatch(U,rule,d,1){a,_->a==Action.LIGHT})
        assertFalse(g.allowed(U,rule,d,500)); assertTrue(g.allowed(U,rule,d,501))
    }
}

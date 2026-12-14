package dev.actionhub
import org.junit.Assert.*
import org.junit.Test
import dev.actionhub.Trigger.*

class MotionsTest {
    private val got=mutableListOf<Trigger>()
    private val m=Motions(Trigger.entries.associateWith { Rule(Action.LIGHT) },got::add)
    @Test fun chop() {
        for(i in 0L..2) { m.accel(i*200,0.0,23.0,0.0); m.accel(i*200+40,0.0,0.0,9.8) }
        assertEquals(listOf(CHOP),got)
    }
    @Test fun twistsNeedReversal() {
        listOf(6.0,0.0,6.0,0.0,-6.0).forEachIndexed { i,d -> m.gyro(i*80L,d) }
        assertEquals(listOf(TWIST),got)
    }
    @Test fun shake() {
        listOf(16.0,0.0,-16.0,0.0,16.0).forEachIndexed { i,d->m.accel(i*70L,d,0.0,0.0) }
        assertEquals(listOf(SHAKE),got)
    }
    @Test fun flipDoesNotRepeatUntilLifted() {
        for(i in 0L..100) m.accel(i*50,0.1,0.2,-9.8)
        assertEquals(listOf(FLIP),got)
    }
    @Test fun pickupRequiresRest() {
        m.accel(0,0.0,12.0,3.0); assertTrue(got.isEmpty())
        for(i in 1L..50) m.accel(i*50,0.0,0.0,9.8)
        m.accel(2600,0.0,12.0,3.0); assertEquals(listOf(PICKUP),got)
    }
    @Test fun pocketAndWalking() {
        m.block(0); m.gyro(100,7.0); m.gyro(150,0.0); m.gyro(200,-6.0)
        for(i in 1L..100) m.accel(i*50,3.0,11.0,2.0)
        assertTrue(got.isEmpty())
    }
}

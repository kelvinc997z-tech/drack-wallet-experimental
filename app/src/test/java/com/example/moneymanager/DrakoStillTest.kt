package com.example.moneymanager

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Lencana Drako di kartu saldo tidak boleh kosong selagi animasinya dimuat: bingkai pertama tersedia sendiri dan tetap tersimpan. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class DrakoStillTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @Test fun everyStageHasAFirstFrameThatSurvivesRelease() {
        for (anim in DrakoStage.entries.mapNotNull { it.anim } + "idle") {
            val still = DrakoFrames.loadStill(app, anim, 2)
            assertNotNull("$anim tanpa bingkai pertama", still)
            val all = DrakoFrames.load(app, anim, 2)
            assertEquals(all.first().width, still!!.width)
            DrakoFrames.release(listOf(anim), 2)
            assertSame(still, DrakoFrames.still(anim, 2))
        }
    }

    @Test fun missingAnimationGivesNull() = assertEquals(null, DrakoFrames.loadStill(app, "tidak-ada", 2))
}

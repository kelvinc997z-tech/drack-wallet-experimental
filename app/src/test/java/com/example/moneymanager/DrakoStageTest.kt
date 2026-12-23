package com.example.moneymanager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DrakoStageTest {
    @Test fun stagesByDays() {
        assertEquals(DrakoStage.EGG, drakoStage(0))
        assertEquals(DrakoStage.CRACK, drakoStage(1))
        assertEquals(DrakoStage.CRACK, drakoStage(2))
        assertEquals(DrakoStage.BABY, drakoStage(3))
        assertEquals(DrakoStage.BABY, drakoStage(6))
        assertEquals(DrakoStage.YOUNG, drakoStage(7))
        assertEquals(DrakoStage.YOUNG, drakoStage(29))
        assertEquals(DrakoStage.ADULT, drakoStage(30))
        assertEquals(DrakoStage.ADULT, drakoStage(400))
    }

    @Test fun stageUpOnlyOnBoundary() {
        assertNull(stageUpToday(0))
        assertEquals(DrakoStage.CRACK, stageUpToday(1))
        assertNull(stageUpToday(2))
        assertEquals(DrakoStage.BABY, stageUpToday(3))
        assertEquals(DrakoStage.YOUNG, stageUpToday(7))
        assertEquals(DrakoStage.ADULT, stageUpToday(30))
        assertNull(stageUpToday(31))
    }

    @Test fun daysLeftAndProgress() {
        assertEquals(1, daysToNextStage(0))
        assertEquals(2, daysToNextStage(1))
        assertEquals(4, daysToNextStage(3))
        assertNull(daysToNextStage(30))
        assertEquals(0f, stageProgress(7), 1e-6f)
        assertEquals(0.5f, stageProgress(5), 1e-6f)
        assertEquals(1f, stageProgress(99), 1e-6f)
    }
}

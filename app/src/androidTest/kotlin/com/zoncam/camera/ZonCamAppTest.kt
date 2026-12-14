package com.zoncam.camera

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ZonCamAppTest {
    @Test
    fun packageName_matchesApplicationId() {
        val appContext = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        assertEquals("com.aircam.camera", appContext.packageName)
    }
}

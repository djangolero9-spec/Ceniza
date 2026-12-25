package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BundledSectors
import com.example.data.local.ColombiaCampaign
import com.example.data.local.SectorCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertTrue("Expected non-blank app_name", appName.isNotBlank())
    }

    @Test
    fun `colombia campaign orders six real cities by ascending population`() {
        val nodes = ColombiaCampaign.nodes
        assertEquals(6, nodes.size)
        assertEquals("Bucaramanga", nodes.first().cityName)
        assertEquals("Bogotá, D.C.", nodes.last().cityName)

        for (i in 0 until nodes.size - 1) {
            assertTrue(
                "Expected ${nodes[i].cityName} (${nodes[i].realPopulation}) <= ${nodes[i + 1].cityName} (${nodes[i + 1].realPopulation})",
                nodes[i].realPopulation <= nodes[i + 1].realPopulation
            )
            assertEquals((nodes[i].realPopulation / 10L).toInt(), nodes[i].simulatedHorde)
        }
        assertEquals(61_850, nodes.first().simulatedHorde)
        assertEquals(794_600, nodes.last().simulatedHorde)
    }

    @Test
    fun `sector codec round trip preserves population world size and water bodies`() {
        val original = BundledSectors.all[1] // Cúcuta (con Río Pamplonita)
        val entity = SectorCodec.toEntity(original)
        val decoded = SectorCodec.decodeToSector(entity)

        assertEquals(3600f, decoded.worldSize, 0.01f)
        assertEquals(original.realPopulation, decoded.realPopulation)
        assertEquals(original.simulatedHordeTotal, decoded.simulatedHordeTotal)
        assertEquals(original.waterBodies.size, decoded.waterBodies.size)
        assertEquals(original.waterBodies.first().isPolygon, decoded.waterBodies.first().isPolygon)
        assertEquals(original.waterBodies.first().points.size, decoded.waterBodies.first().points.size)
        assertEquals(original.hiddenOutbreakZones.size, decoded.hiddenOutbreakZones.size)
        assertEquals(3, decoded.landmarks.size)
        assertEquals(original.landmarks.first().name, decoded.landmarks.first().name)
        assertTrue(decoded.hasWater)
    }
}

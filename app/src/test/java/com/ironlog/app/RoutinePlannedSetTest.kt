package com.ironlog.app

import com.ironlog.app.data.local.Converters
import com.ironlog.app.data.model.RoutinePlannedSet
import com.ironlog.app.data.model.SetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutinePlannedSetTest {

    private val converters = Converters()

    @Test
    fun `round-trips all set types and cluster parameters via Converters`() {
        val input = listOf(
            RoutinePlannedSet(setType = SetType.WARMUP, targetWeightKg = 40.0, targetReps = "10"),
            RoutinePlannedSet(setType = SetType.NORMAL, targetWeightKg = 80.5, targetReps = "8-12", targetRpe = 8.5f),
            RoutinePlannedSet(setType = SetType.DROP_SET, targetWeightKg = 60.0, targetReps = "12"),
            RoutinePlannedSet(setType = SetType.FAILURE, targetWeightKg = null, targetReps = "8"),
            RoutinePlannedSet(
                setType = SetType.CLUSTER,
                targetWeightKg = 100.0,
                targetReps = "4",
                targetRpe = 9.0f,
                clusterMiniSets = 4,
                clusterRepsPerMini = 1,
                clusterIntraRestSeconds = 30
            )
        )

        val encoded = converters.fromRoutinePlannedSets(input)
        assertTrue(encoded.isNotBlank())

        val decoded = converters.toRoutinePlannedSets(encoded)
        assertEquals(input.size, decoded.size)
        assertEquals(SetType.WARMUP, decoded[0].setType)
        assertEquals(80.5, decoded[1].targetWeightKg!!, 0.001)
        assertEquals("8-12", decoded[1].targetReps)
        assertEquals(8.5f, decoded[1].targetRpe!!, 0.001f)
        assertNull(decoded[3].targetWeightKg)

        val cluster = decoded[4]
        assertEquals(SetType.CLUSTER, cluster.setType)
        assertEquals(4, cluster.clusterMiniSets)
        assertEquals(1, cluster.clusterRepsPerMini)
        assertEquals(30, cluster.clusterIntraRestSeconds)
    }

    @Test
    fun `handles empty, blank, and malformed planned sets safely`() {
        assertEquals("", converters.fromRoutinePlannedSets(emptyList()))
        assertTrue(converters.toRoutinePlannedSets(null).isEmpty())
        assertTrue(converters.toRoutinePlannedSets("").isEmpty())
        assertTrue(converters.toRoutinePlannedSets("   ").isEmpty())
        assertTrue(converters.toRoutinePlannedSets("not-json").isEmpty())
    }
}

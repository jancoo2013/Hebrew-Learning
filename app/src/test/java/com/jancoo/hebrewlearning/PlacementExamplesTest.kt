package com.jancoo.hebrewlearning

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class PlacementExamplesTest {
    @Test fun eachLevelHasTenDistinctExamples() {
        assertEquals(Placement.labels.size, Placement.examplePools.size)
        Placement.examplePools.forEach { pool ->
            assertEquals(10, pool.size)
            assertEquals(10, pool.distinct().size)
            assertTrue(pool.all { it.isNotBlank() })
        }
    }
    @Test fun refreshChangesEveryDisplayedExample() {
        val random = Random(42)
        var previous = Placement.newExampleIndices(random = random)
        repeat(1000) {
            val next = Placement.newExampleIndices(previous, random)
            assertEquals(7, next.size)
            next.forEachIndexed { level, index ->
                assertTrue(index in Placement.examplePools[level].indices)
                assertNotEquals(previous[level], index)
            }
            previous = next
        }
    }
    @Test fun eachVariantCanBeSelected() {
        val random = Random(17)
        val seen = List(7) { mutableSetOf<Int>() }
        repeat(1000) {
            Placement.newExampleIndices(random = random).forEachIndexed { level, index -> seen[level].add(index) }
        }
        seen.forEach { assertEquals((0..9).toSet(), it) }
    }
    @Test fun examplesDoNotChangePlacementQuestionsOrScoring() {
        val before = (1..6).map(Placement::questions)
        Placement.newExampleIndices()
        assertEquals(before, (1..6).map(Placement::questions))
        assertEquals(2, Placement.result(2, 3).suggestedBand)
    }
}

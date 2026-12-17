package com.jancoo.hebrewlearning.data

import com.jancoo.hebrewlearning.adaptive.*
import com.jancoo.hebrewlearning.placementQuestions
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class RootRuntimeIntegrationTest {
    private val assets = File(checkNotNull(System.getProperty("catalogAssetsDir")))
    private fun load(expanded: Boolean) =
        (CatalogRepository({ name -> File(assets, name).inputStream() }, expanded).load() as CatalogState.Ready).catalog

    @Test fun expandedCatalogConnectsBankAndAllFamilies() {
        val old = load(false)
        val catalog = load(true)
        val runtime = requireNotNull(catalog.rootRuntime)
        assertEquals(680, catalog.entries.size)
        assertEquals(680, catalog.categories.sumOf { it.wordCount })
        assertEquals(680, runtime.curriculum.eligibleIds.size)
        assertEquals(116, runtime.curriculum.families.size)
        assertEquals(649, placementQuestions(catalog.entries, runtime).size)
        assertEquals(old.difficultyBands, catalog.difficultyBands.filterKeys { it in old.difficultyBands })
        assertEquals(old.entries.map { it.id }.toSet(), StoryPolicy.countingIds(runtime.curriculum.eligibleIds))
        for (band in 1..6) {
            val plan = RootLessonPlanner.plan(runtime.curriculum, band, emptyList(), emptyMap(), 0)
            assertTrue(plan.steps.isNotEmpty())
            assertTrue(plan.validFor(runtime.curriculum))
            assertEquals(plan, RootLessonQueueCodec.decode(RootLessonQueueCodec.encode(plan), runtime.curriculum))
            assertTrue(plan.targetIds.size <= 10)
            assertTrue(plan.newIds.size <= 3)
        }
    }

    @Test fun newWordsDoNotLowerStoryUnlockThreshold() {
        val catalog = load(true)
        val ids = catalog.entries.map { it.id }.toSet()
        val oldPrerequisites = StoryPolicy.cumulative(1)
        val additions = ids - StoryPolicy.countingIds(ids)
        assertEquals(0, StoryPolicy.readyThrough(ids, oldPrerequisites + additions))
        assertEquals(1, StoryPolicy.readyThrough(ids, emptySet(), previous = 1))
    }

    @Test fun expandedRepositoryFailsClosedWhenBankIsMissing() {
        val repository = CatalogRepository({ name ->
            if (name == "hebrew-recognition-bank-680.json") throw java.io.FileNotFoundException(name)
            File(assets, name).inputStream()
        }, true)
        assertEquals(CatalogState.Unavailable, repository.load())
    }
}

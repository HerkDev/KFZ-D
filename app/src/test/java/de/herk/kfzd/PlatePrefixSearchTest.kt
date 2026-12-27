package de.herk.kfzd

import de.herk.kfzd.data.loader.AuthoritySeriesPlateAssetLoader
import de.herk.kfzd.data.loader.DiplomaticPlateAssetLoader
import de.herk.kfzd.data.loader.GeographicalPlateAssetLoader
import de.herk.kfzd.data.loader.SpecialPlateAssetLoader
import de.herk.kfzd.data.matcher.PlatePrefixSearch
import de.herk.kfzd.data.model.PlateEntry
import de.herk.kfzd.data.model.PlateStatus
import de.herk.kfzd.data.repository.InMemoryPlateRepository
import de.herk.kfzd.data.repository.PlateRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlatePrefixSearchTest {
    private val authoritySeriesEntries = AuthoritySeriesPlateAssetLoader.parse(
        File("src/main/assets/data/german_authority_series.json").inputStream()
    )
    private val allEntries =
        GeographicalPlateAssetLoader.parse(File("src/main/assets/data/german_plate_identifiers.json").inputStream()) +
            SpecialPlateAssetLoader.parse(File("src/main/assets/data/german_special_identifiers.json").inputStream()) +
            DiplomaticPlateAssetLoader.parse(File("src/main/assets/data/german_diplomatic_identifiers.json").inputStream()) +
            authoritySeriesEntries
    private val repository = InMemoryPlateRepository(allEntries, authoritySeriesEntries)
    private val search = PlatePrefixSearch(repository)

    private fun fakeRepository(vararg identifiers: String) = object : PlateRepository {
        private val list = identifiers.map {
            PlateEntry(it, listOf(it), "Test", PlateStatus.ACTIVE)
        }

        override fun findByIdentifier(identifier: String): PlateEntry? = list.firstOrNull { it.identifier == identifier }
        override fun identifiers(): Set<String> = list.map { it.identifier }.toSet()
        override fun entries(): List<PlateEntry> = list
    }

    @Test
    fun prefixMatchesIncludeExactIdentifierInAlphabeticalOrder() {
        val hits = search.search("M")

        assertTrue(hits.size > 1)
        assertTrue(hits.contains("M"))
        assertTrue(hits.all { it.startsWith("M") })
        assertEquals(hits.sorted(), hits)
        assertEquals(hits.distinct(), hits)
    }

    @Test
    fun inputIsNormalizedAndCaseInsensitive() {
        assertEquals(search.search("BA"), search.search(" ba "))
        assertEquals(3, search.search("BA").size)
    }

    @Test
    fun completeIdentifierWithoutContinuationHasSingleHit() {
        assertEquals(1, search.search("BAD").size)
    }

    @Test
    fun unknownAndEmptyInputHaveNoHits() {
        assertTrue(search.search("QQQ").isEmpty())
        assertTrue(search.search("").isEmpty())
        assertTrue(search.search("   ").isEmpty())
    }

    @Test
    fun specialCharactersWithoutMatchingDataYieldNoHitsAndNoError() {
        val plainSearch = PlatePrefixSearch(fakeRepository("BA", "BAD", "M", "HH"))
        listOf("Ä", "Ü", "Ö", "ß", "ÄÖ", "MÄ", "ÜB", "SS", "A-Ä", "?", "%", "é").forEach { input ->
            assertTrue("input $input", plainSearch.search(input).isEmpty())
            assertTrue("input $input", plainSearch.searchOrEmpty(input).isEmpty())
        }
    }

    @Test
    fun specialCharacterIdentifiersMatchFromTheLeftWhenTheDataHasThem() {
        val umlauts = fakeRepository("ÄB", "ÜA", "ÖL", "XÄ", "AÄ")
        val umlautSearch = PlatePrefixSearch(umlauts)

        assertEquals(listOf("ÄB"), umlautSearch.search("Ä"))
        assertEquals(listOf("ÖL"), umlautSearch.search("ö".uppercase()))
        assertTrue(umlautSearch.search("B").isEmpty())
    }

    @Test
    fun hitsStartAtTheLeftAndNeverInTheMiddleOrAtTheEnd() {
        assertTrue(search.search("A").none { !it.startsWith("A") })
        assertTrue(search.search("A").none { it == "BA" || it == "BAD" })
        assertTrue(search.search("D").none { it.startsWith("BA") })
        assertTrue(search.search("AD").none { it == "BAD" })
    }

    @Test
    fun digitsAndHyphenMatchFromTheLeft() {
        val hits = search.search("0-1")

        assertTrue(hits.isNotEmpty())
        assertTrue(hits.all { it.startsWith("0-1") })
    }

    @Test
    fun threeThousandHitsAreReturnedSortedWithoutDuplicates() {
        val ids = (0 until 3000).map { "M" + it.toString().padStart(4, '0') }
        val big = PlatePrefixSearch(fakeRepository(*(ids + ids.take(10)).shuffled().toTypedArray()))

        val hits = big.search("M")

        assertEquals(ids, hits)
    }

    @Test
    fun failingRepositoryYieldsNoHitsInsteadOfThrowing() {
        val failing = object : PlateRepository {
            override fun findByIdentifier(identifier: String): PlateEntry? = error("boom")
            override fun identifiers(): Set<String> = error("boom")
            override fun entries(): List<PlateEntry> = error("boom")
        }

        assertTrue(PlatePrefixSearch(failing).searchOrEmpty("M").isEmpty())
    }
}

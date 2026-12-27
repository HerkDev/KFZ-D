package de.herk.kfzd.data.matcher

import de.herk.kfzd.data.repository.PlateRepository

class PlatePrefixSearch(private val repository: PlateRepository) {
    fun search(input: String): List<String> {
        val prefix = IdentifierNormalizer.normalize(input)
        if (prefix.isEmpty()) return emptyList()

        return repository.entries()
            .map { it.identifier }
            .filter { IdentifierNormalizer.normalize(it).startsWith(prefix) }
            .distinct()
            .sorted()
    }

    // The preview is a goodie: any failure must degrade to "no preview", never to a crash.
    fun searchOrEmpty(input: String): List<String> =
        runCatching { search(input) }.getOrDefault(emptyList())
}

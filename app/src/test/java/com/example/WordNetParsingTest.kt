package com.example

import com.example.core.dictionary.DictionaryEngine
import com.example.core.dictionary.parseWordNetLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WordNetParsingTest {

    @Test
    fun parsesEveryLemmaWithPartOfSpeechDefinitionAndExample() {
        val line = "00002684 03 n 02 object 0 physical_object 0 039 @ 00001930 n 0000 | " +
            "a tangible and visible entity; an entity that can cast a shadow; " +
            "\"it was full of rackets, balls and other objects\""
        val entries = parseWordNetLine(line)
        assertEquals(2, entries.size)
        assertEquals("object", entries[0].word)
        assertEquals("physical object", entries[1].word)
        assertEquals("noun", entries[0].partOfSpeech)
        assertEquals("a tangible and visible entity; an entity that can cast a shadow", entries[0].definition)
        assertEquals("it was full of rackets, balls and other objects", entries[0].example)
    }

    @Test
    fun skipsLicenseHeadersAndMapsVerbLines() {
        assertTrue(parseWordNetLine("  1 This software and database is being provided to you, the LICENSEE, by").isEmpty())
        assertTrue(parseWordNetLine("").isEmpty())
        val entries = parseWordNetLine(
            "00002325 29 v 01 respire 1 005 \$ 00001740 v 0000 | " +
                "undergo the biomedical and metabolic processes of respiration"
        )
        assertEquals(1, entries.size)
        assertEquals("respire", entries[0].word)
        assertEquals("verb", entries[0].partOfSpeech)
        assertNull(entries[0].example)
    }

    @Test
    fun stemsIrregularInflectionsAndResolvesPossessives() {
        assertTrue(DictionaryEngine.candidateStems("went").contains("go"))
        assertTrue(DictionaryEngine.candidateStems("children").contains("child"))
        assertTrue(DictionaryEngine.candidateStems("children's").contains("child"))
        assertTrue(DictionaryEngine.candidateStems("wolves").contains("wolf"))
        assertTrue(DictionaryEngine.candidateStems("running").contains("run"))
        assertTrue(DictionaryEngine.candidateStems("happier").contains("happy"))
    }
}

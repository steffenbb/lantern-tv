package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.Person
import io.github.steffenbb.lanterntv.api.model.mergedById
import kotlin.test.Test
import kotlin.test.assertEquals

/** A person credited twice is one entry (rows key people by id; a repeated id crashed the phone's cast row). */
class CastMergeTest {
    @Test
    fun `a person credited twice is one entry with both roles, in the first place`() {
        val cast = listOf(
            Person("78597", "Anna", "Anna", "a.jpg"),
            Person("2", "Bo", "Bo"),
            Person("78597", "Anna", "Fortæller", null),
            Person(null, "Uden id", "X"),
            Person(null, "Uden id", "Y"),
            Person("78597", "Anna", "Anna"),
        )
        val merged = cast.mergedById()
        assertEquals(listOf("78597", "2", null, null), merged.map { it.id })
        assertEquals("Anna / Fortæller", merged[0].character)
        assertEquals("a.jpg", merged[0].photo)
        assertEquals(listOf("X", "Y"), merged.drop(2).map { it.character })
    }
}

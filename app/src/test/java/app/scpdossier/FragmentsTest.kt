package app.scpdossier.data

import org.junit.Assert.*
import org.junit.Test

class FragmentsTest {
    private val src = "верх\n[[module ListPages  category=\"fragment\" parent=\".\" limit=\"1\" order=\"created_at\" offset=\"@URL|0\"]]\n%%content%%\n[[/module]]\nниз"
    private val kids = listOf("fragment:b", "log-1", "fragment:a")

    @Test fun orderOfParts() {
        assertEquals(Fragments.Order.Created, Fragments.order(src))
        assertEquals(Fragments.Order.Random, Fragments.order(src.replace("created_at", "random")))
        assertNull(Fragments.order("[[module ListPages tags=\"a\"]]%%title%%[[/module]]"))
        assertEquals(listOf("fragment:b", "fragment:a"), Fragments.sort(kids, Fragments.Order.Created) { if (it.endsWith("b")) "2019" else "2020" })
        assertEquals(listOf("fragment:a", "fragment:b"), Fragments.sort(kids, Fragments.Order.Name) { null })
    }
    @Test fun textIsPutInPlace() = assertEquals("верх\nцена $1 \\n\nниз", Fragments.fill(src, "т", "цена $1 \\n"))
}

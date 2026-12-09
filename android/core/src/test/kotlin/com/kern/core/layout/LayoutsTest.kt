package com.kern.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutsTest {
    @Test fun `every row fits its layout width`() {
        for ((id, l) in Layouts.all) for ((lid, rows) in l.layers) rows.forEachIndexed { r, row ->
            assertTrue("$id/$lid row $r is ${row.totalWidth} wide, limit ${l.width}", row.totalWidth <= l.width + 1e-9)
        }
    }

    @Test fun `every layer has a backspace and text layers have space return and globe`() {
        for ((id, l) in Layouts.all) for ((lid, rows) in l.layers) {
            val keys = rows.flatMap { it.keys }
            assertTrue("$id/$lid needs backspace", keys.any { it is BackspaceKey })
            if (l.kind == "text") {
                assertTrue("$id/$lid needs space", keys.any { it is SpaceKey })
                assertTrue("$id/$lid needs return", keys.any { it is ReturnKey })
                assertTrue("$id/$lid needs a next-keyboard key", keys.any { it is NextKeyboardKey })
            }
        }
    }

    @Test fun `layer keys point at layers that exist`() {
        for ((id, l) in Layouts.all) for ((lid, rows) in l.layers) for (k in rows.flatMap { it.keys }.filterIsInstance<LayerKey>())
            assertTrue("$id/$lid -> ${k.to}", k.to in l.layers)
    }

    @Test fun `no duplicate characters inside a layer`() {
        for ((id, l) in Layouts.all) for ((lid, rows) in l.layers) {
            val chars = rows.flatMap { it.keys }.filterIsInstance<CharKey>().map { it.c }
            assertEquals("$id/$lid", chars.size, chars.toSet().size)
        }
    }

    @Test fun `english letters layer is qwerty`() {
        val rows = Layouts.all.getValue("en-qwerty").layers.getValue("letters")
        assertEquals("qwertyuiop", rows[0].keys.filterIsInstance<CharKey>().joinToString("") { it.c })
        assertEquals("asdfghjkl", rows[1].keys.filterIsInstance<CharKey>().joinToString("") { it.c })
        assertEquals("zxcvbnm", rows[2].keys.filterIsInstance<CharKey>().joinToString("") { it.c })
        assertEquals("Q", (rows[0].keys[0] as CharKey).shift)
    }

    @Test fun `keyboard type maps point at real layers`() {
        for ((name, target) in Layouts.iosKeyboardTypes + Layouts.androidInputTypes) {
            val (lid, layer) = target.split("/")
            assertTrue("$name -> $target", Layouts.all[lid]?.layers?.containsKey(layer) == true)
        }
    }

    @Test fun `number decimal and phone fields get pad layouts`() {
        for (n in listOf("numberPad", "phonePad", "decimalPad", "asciiCapableNumberPad"))
            assertEquals(n, "pad", Layouts.all.getValue(Layouts.iosKeyboardTypes.getValue(n).substringBefore("/")).kind)
        for (n in listOf("number", "numberDecimal", "phone"))
            assertEquals(n, "pad", Layouts.all.getValue(Layouts.androidInputTypes.getValue(n).substringBefore("/")).kind)
    }
}

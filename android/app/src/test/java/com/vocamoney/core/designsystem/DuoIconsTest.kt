package com.vocamoney.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.addPathNodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuoIconsTest {

    @Test
    fun everyGlyphHasAnOutlineAndParses() {
        for (glyph in DuoGlyph.entries) {
            assertTrue("${glyph.name} has no outline", glyph.layers.any { it.kind == DuoLayer.Kind.Line || it.kind == DuoLayer.Kind.Solid })
            for (layer in glyph.layers) {
                assertTrue("${glyph.name} has an empty path", addPathNodes(layer.pathData).isNotEmpty())
            }
        }
    }

    @Test
    fun builtVectorKeepsOneShapePerLayer() {
        for (glyph in DuoGlyph.entries) {
            val vector = glyph.toImageVector(Color.White, VocaColors.BrandGreen)
            assertEquals(24f, vector.viewportWidth)
            assertEquals(glyph.layers.size, vector.root.count { it is VectorPath })
        }
    }
}

package com.karuhundeveloper.cameratransfer.codec

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class HomographyTest {

    @Test
    fun exactCornerMappingAndInteriorProjection() {
        val src = arrayOf(
            floatArrayOf(0f, 0f),
            floatArrayOf(44f, 0f),
            floatArrayOf(44f, 44f),
            floatArrayOf(0f, 44f),
        )
        val dst = arrayOf(
            floatArrayOf(82f, 54f),
            floatArrayOf(430f, 70f),
            floatArrayOf(468f, 452f),
            floatArrayOf(46f, 428f),
        )
        val h = Homography.fromQuad(src, dst)
        assertNotNull(h)

        val out = FloatArray(2)
        for (i in 0 until 4) {
            h!!.project(src[i][0], src[i][1], out)
            assertEquals(dst[i][0], out[0], 0.01f)
            assertEquals(dst[i][1], out[1], 0.01f)
        }

        // Compose with inverse and verify interior round-trip precision < 0.02 cells.
        val hInv = Homography.fromQuad(dst, src)!!
        val back = FloatArray(2)
        for (v in listOf(5.5f, 17.2f, 22.0f, 38.7f)) {
            for (u in listOf(4.2f, 13.8f, 22.0f, 40.1f)) {
                h!!.project(u, v, out)
                hInv.project(out[0], out[1], back)
                assertEquals(u, back[0], 0.02f)
                assertEquals(v, back[1], 0.02f)
            }
        }
    }
}

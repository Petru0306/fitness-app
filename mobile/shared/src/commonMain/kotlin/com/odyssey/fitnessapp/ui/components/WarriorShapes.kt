package com.odyssey.fitnessapp.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import com.odyssey.fitnessapp.domain.Sex

/**
 * The warrior's outlines, original drawings kept as a few points each: only the right half of the
 * body is described (x = distance from the middle, y from the crest down) and mirrored; the points
 * are joined by a smooth closed curve. One figure is [WIDTH] × [HEIGHT]. The woman is the same
 * figure with other proportions ([widthAt]), so the two never drift apart.
 */
internal object WarriorShapes {
    const val WIDTH = 92f
    const val HEIGHT = 222f

    class Figure(
        val body: Path,
        /** A muscle may have several parts. */
        val muscles: List<Pair<String, Path>>,
        val helmet: Path,
        val crest: Path,
        /** The eye slit and nose guard's gap of the helmet, from the front. */
        val eyes: Path?,
    )

    fun front(sex: Sex?): Figure = if (sex == Sex.FEMALE) frontWoman else frontMan
    fun back(sex: Sex?): Figure = if (sex == Sex.FEMALE) backWoman else backMan

    private val frontMan by lazy { figure(FRONT, false, true) }
    private val frontWoman by lazy { figure(FRONT, true, true) }
    private val backMan by lazy { figure(BACK, false, false) }
    private val backWoman by lazy { figure(BACK, true, false) }

    private const val BODY =
        "0,30 6,32 6.3,40 14,46 24,49.5 30,57 32,69 33.5,81 35.5,92 39,103 40,116 42,125 40,134 36.5,133 34.5,118 " +
            "31,104 28,90 25.5,78 23,67 21.5,78 18,94 19.5,106 22,121 21.5,142 17.5,160 18,170 19,181 16,197 12.5,207 " +
            "15.5,215 9,218 5.5,213 6.5,204 6.8,184 7,165 3.5,142 0.8,122"

    private val FOREARM = "30,91 34.5,91.5 38,103 38.6,116 35.6,116 32,103.5"

    private val FRONT = listOf(
        "neck" to "1,38 5,38 5.6,44 2,47",
        "traps" to "7.5,42.5 10,45 17,48.3 8.5,48.5",
        "chest" to "1.2,52 8,50 16,52.5 20.5,58.5 18.5,66.5 11,70 1.5,68.5",
        "shoulders" to "19.5,50 25,52 29,58.5 30,67 26.5,68.5 23,60.5",
        "biceps" to "25.5,70.5 30,70.5 31.8,79 32.8,87.5 29.5,88 27,80",
        "forearms" to FOREARM,
        "abdominals" to "1.2,73 7,73 8,79 1.2,80",
        "abdominals" to "1.2,82 8,81.5 8,88.5 1.2,89.5",
        "abdominals" to "1.2,91.5 8,91 7.5,99 5,108 1.2,112",
        "abdominals" to "10.5,73 19.5,70.5 18.8,80 16,93 16,100 10.5,97 10.3,84",
        "abductors" to "16,104 18.5,107 20,114 18,116 15.5,110",
        "quadriceps" to "11.5,111 16.5,118 20,125 19.8,143 16,158 12.5,150 10.5,130",
        "quadriceps" to "8.7,131 10.2,140 11.8,152 11,161 8,159 6.4,146",
        "adductors" to "1.8,119 8.5,113 9,120 7.2,128 5.4,141 3.6,134",
        "calves" to "14.5,171 17.5,180 15.3,195 13.2,184",
        "calves" to "8,171 10,181 9.3,195 7.8,184",
    )

    private val BACK = listOf(
        "neck" to "1,37 5,37 5.4,42 1,43",
        "traps" to "1,45 6,43.5 16,48.3 10,55 4.8,66 1,75",
        "shoulders" to "18,50.5 25,52 29,58.5 30,67 26,67.5 21.5,59 14.5,54.5",
        "middle_back" to "11.8,56.5 19.5,60.5 20.5,66 8,69 6.3,66.5",
        "lats" to "5.5,71 12,70 20.8,68 20.5,78 17,89 10.5,94 4,83",
        "lower_back" to "1,79 3.5,86 9.5,97 8.5,104 1,106",
        "triceps" to "25.5,70 30,69.5 32.3,80 33,88.5 29.5,88 26.8,79",
        "forearms" to FOREARM,
        "glutes" to "1.2,109 8,106 14,108.5 16.8,117 12.5,125 1.8,124",
        "abductors" to "13.5,100 17.5,103 20.2,111 20.6,120 18.6,117 16.3,107",
        "hamstrings" to "12,128.5 16,125.5 20.5,126 20,140 16.5,157 13.3,150",
        "hamstrings" to "3.6,127.5 10.2,128.5 11.5,148 9.5,159 5.8,146",
        "calves" to "12.8,167 17,171 18,182 14.8,194 12.8,184",
        "calves" to "8,167 11.2,168 11.2,184 9.3,194 7.5,182",
    )

    // The helmet from the front: dome and long cheek pieces; from behind: dome and neck guard.
    private const val HELMET_FRONT = "0,8 8,10.5 12,19 11.3,28 12.5,36 7.5,38.5 3.2,42 2.2,34 0,33"
    private const val HELMET_BACK = "0,8 8,10.5 12,19 11.3,29 14,37.5 7,39.5 0,40"
    private const val CREST_FRONT = "0,0.5 7,2.5 12.5,10 13.5,19 10,11 5,7.5 0,6.8"
    private const val CREST_BACK = "0,0.5 2.6,2 3.2,16 2.4,32 0,36"
    private const val EYES = "1.8,23 5,21.3 9.2,23.3 6,25.8 2.4,25.6 2.2,31 1.6,31"

    private fun figure(muscles: List<Pair<String, String>>, woman: Boolean, front: Boolean): Figure {
        val width: (Float, Float) -> Float = if (woman) ::widthAt else { _, _ -> 1f }
        fun whole(points: String) = half(points, width).let { right -> smooth(right + right.asReversed().map { Offset(WIDTH - it.x, it.y) }) }
        fun pair(points: String) = half(points, width).let { right ->
            smooth(right).apply { addPath(smooth(right.map { Offset(WIDTH - it.x, it.y) })) }
        }
        return Figure(
            body = whole(BODY),
            muscles = muscles.map { (name, points) -> name to pair(points) },
            helmet = whole(if (front) HELMET_FRONT else HELMET_BACK),
            crest = whole(if (front) CREST_FRONT else CREST_BACK),
            eyes = if (front) pair(EYES) else null,
        )
    }

    /** A woman's width against a man's, from the crest down: narrower shoulders and waist, wider hips. */
    private val WOMAN = listOf(0f to 0.94f, 40f to 0.9f, 52f to 0.86f, 70f to 0.86f, 92f to 0.84f, 110f to 1f, 124f to 1.02f, 165f to 0.95f, 222f to 0.92f)

    private fun widthAt(x: Float, y: Float): Float {
        // The arms hang straight down past the hips instead of following them out.
        if (x >= 25f && y > 70f) return 0.87f
        val next = WOMAN.indexOfFirst { it.first >= y }.coerceAtLeast(1)
        val (y0, w0) = WOMAN[next - 1]
        val (y1, w1) = WOMAN[next]
        return w0 + (w1 - w0) * ((y - y0) / (y1 - y0)).coerceIn(0f, 1f)
    }

    private fun half(points: String, width: (Float, Float) -> Float): List<Offset> = points.split(' ').map { point ->
        val (x, y) = point.split(',').map(String::toFloat)
        Offset(WIDTH / 2 + x * width(x, y), y)
    }

    /** A closed Catmull-Rom curve through [points]. */
    private fun smooth(points: List<Offset>): Path = Path().apply {
        val n = points.size
        moveTo(points[0].x, points[0].y)
        for (i in 0 until n) {
            val before = points[(i + n - 1) % n]
            val from = points[i]
            val to = points[(i + 1) % n]
            val after = points[(i + 2) % n]
            val a = from + (to - before) / TENSION
            val b = to - (after - from) / TENSION
            cubicTo(a.x, a.y, b.x, b.y, to.x, to.y)
        }
        close()
    }

    /** 6 is the classic curve; a little more keeps the corners of small muscles crisp. */
    private const val TENSION = 7f
}

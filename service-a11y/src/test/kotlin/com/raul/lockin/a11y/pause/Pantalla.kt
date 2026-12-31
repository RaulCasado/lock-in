package com.raul.lockin.a11y.pause

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import io.mockk.every
import io.mockk.mockk
import kotlin.math.roundToInt

internal class Pantalla(
    text: String,
    private val pkg: String,
    ancho: Int,
    alto: Int,
    offsetX: Int = 0,
    offsetY: Int = 0,
) {
    private class Fila(
        val depth: Int,
        val cls: String,
        val state: String,
        val rect: IntArray,
        val id: String,
    )
    private val filas = text.lines().filter { it.isNotBlank() }.map { line ->
        val p = line.split('\t')
        Fila(p[0].toInt(), p[1], p[2], p[3].split(',').map(String::toInt).toIntArray(), p[4])
    }
    private val children = List(filas.size) { mutableListOf<Int>() }
    private val bounds = Array(filas.size) { IntArray(4) }
    private val visible = BooleanArray(filas.size)
    private val underRoot = BooleanArray(filas.size)
    private val cache = HashMap<Int, AccessibilityNodeInfo>()
    private val sx = ancho / 1080.0
    private val sy = alto / 2400.0
    val root: AccessibilityNodeInfo
    init {
        val stack = ArrayDeque<Int>()
        for (i in filas.indices) {
            val fila = filas[i]
            while (stack.isNotEmpty() && filas[stack.last()].depth >= fila.depth) stack.removeLast()
            val parent = stack.lastOrNull() ?: -1
            if (parent >= 0) children[parent] += i
            stack.addLast(i)
            val baseX = if (parent >= 0) bounds[parent][0] else offsetX
            val baseY = if (parent >= 0) bounds[parent][1] else offsetY
            bounds[i][0] = baseX + (fila.rect[0] * sx).roundToInt()
            bounds[i][1] = baseY + (fila.rect[1] * sy).roundToInt()
            bounds[i][2] = baseX + (fila.rect[2] * sx).roundToInt()
            bounds[i][3] = baseY + (fila.rect[3] * sy).roundToInt()
            visible[i] = fila.state.contains('V') && (parent < 0 || visible[parent])
            underRoot[i] = i == 0 || (parent >= 0 && underRoot[parent])
        }
        root = nodo(0)
        every { root.findAccessibilityNodeInfosByViewId(any()) } answers {
            val query = firstArg<String>()
            filas.indices.filter { underRoot[it] && viewId(it) == query }.map(::nodo)
        }
    }
    private fun viewId(i: Int): String? {
        val raw = filas[i].id
        return when {
            raw == "-" -> null
            raw.startsWith("app:id/") -> "$pkg:id/${raw.removePrefix("app:id/")}"
            else -> raw
        }
    }
    private fun nodo(i: Int): AccessibilityNodeInfo = cache.getOrPut(i) {
        mockk<AccessibilityNodeInfo>(relaxed = true).also { node ->
            every { node.packageName } returns pkg
            every { node.className } returns filas[i].cls
            every { node.viewIdResourceName } returns viewId(i)
            every { node.isVisibleToUser } returns visible[i]
            every { node.isSelected } returns filas[i].state.contains('S')
            every { node.getBoundsInScreen(any()) } answers {
                firstArg<Rect>().set(bounds[i][0], bounds[i][1], bounds[i][2], bounds[i][3])
            }
            every { node.childCount } returns children[i].size
            every { node.getChild(any()) } answers { children[i].getOrNull(firstArg<Int>())?.let(::nodo) }
        }
    }
}
internal fun pantalla(
    name: String,
    pkg: String,
    ancho: Int,
    alto: Int,
    ox: Int = 0,
    oy: Int = 0,
): Pantalla = Pantalla(
    checkNotNull(Pantalla::class.java.getResourceAsStream("/pantallas/$name")).bufferedReader().use { it.readText() },
    pkg,
    ancho,
    alto,
    ox,
    oy,
)

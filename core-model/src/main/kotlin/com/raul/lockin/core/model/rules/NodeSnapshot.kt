package com.raul.lockin.core.model.rules

/** Never contains text. */
data class NodeBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)

    companion object {
        val EMPTY = NodeBounds(0, 0, 0, 0)
    }
}

data class NodeSnapshot(
    val viewId: String,
    val className: String? = null,
    val bounds: NodeBounds = NodeBounds.EMPTY,
    val visible: Boolean = true,
    val selected: Boolean = false,
) {
    init {
        require(viewId.isNotBlank()) { "viewId must not be blank" }
    }

    fun matches(id: String): Boolean = viewId == id || viewId.endsWith("/$id") || viewId.endsWith(":id/$id")
}

data class WindowBounds(val width: Int, val height: Int) {
    init {
        require(width >= 0 && height >= 0) { "window size must be >= 0" }
    }
}

data class SurfaceDetection(val type: SurfaceType, val confidence: Double = 0.9)

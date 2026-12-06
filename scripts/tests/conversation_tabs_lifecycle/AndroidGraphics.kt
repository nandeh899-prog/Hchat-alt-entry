package android.graphics

data class Rect(var left: Int, var top: Int, var right: Int, var bottom: Int) {
    constructor(other: Rect): this(other.left, other.top, other.right, other.bottom)
}

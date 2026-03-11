package com.example.humanactivityrec

object ActivityLabelMapper {
    private val labels = mapOf(
        0 to "\u6b65\u884c",
        1 to "\u4e0a\u697c",
        2 to "\u4e0b\u697c",
        3 to "\u9759\u6b62"
    )

    fun labelFor(classIndex: Int): String = labels[classIndex] ?: "\u672a\u77e5"
}

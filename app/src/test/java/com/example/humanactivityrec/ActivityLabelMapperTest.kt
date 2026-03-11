package com.example.humanactivityrec

import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityLabelMapperTest {

    @Test
    fun labelOrder_matchesTrainingOutput() {
        assertEquals("\u6b65\u884c", ActivityLabelMapper.labelFor(0))
        assertEquals("\u4e0a\u697c", ActivityLabelMapper.labelFor(1))
        assertEquals("\u4e0b\u697c", ActivityLabelMapper.labelFor(2))
        assertEquals("\u9759\u6b62", ActivityLabelMapper.labelFor(3))
    }

    @Test
    fun labelFor_unknownIndex_returnsFallback() {
        assertEquals("\u672a\u77e5", ActivityLabelMapper.labelFor(100))
    }
}

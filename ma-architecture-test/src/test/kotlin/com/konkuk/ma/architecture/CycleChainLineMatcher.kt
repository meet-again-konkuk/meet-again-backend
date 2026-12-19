package com.konkuk.ma.architecture

import com.tngtech.archunit.library.freeze.ViolationLineMatcher

class CycleChainLineMatcher : ViolationLineMatcher {
    override fun matches(stored: String, actual: String): Boolean = normalized(stored) == normalized(actual)

    private fun normalized(violation: String): String {
        val text = violation.replace(ESCAPED_LINE_BREAK, "\n")
        if (!text.startsWith(CYCLE_HEADER)) return text.replace(SOURCE_LINE, ")").replace(SYNTHETIC_NUMBER, "\\$")
        // 외부 제약: ArchUnit cycle violation 문구는 edge 마다 의존 목록·생략 수를 담아, 의존 하나만 늘거나 줄어도 다른 violation 이 된다.
        return text.substringBefore(FIRST_EDGE).replace(WHITESPACE, " ").trim()
    }

    companion object {
        private const val CYCLE_HEADER = "Cycle detected:"
        private const val FIRST_EDGE = "1. Dependencies of"
        private val ESCAPED_LINE_BREAK = Regex("""\\\r?\n""")
        private val WHITESPACE = Regex("""\s+""")
        private val SOURCE_LINE = Regex(""":\d+\)""")
        private val SYNTHETIC_NUMBER = Regex("""\$\d+""")
    }
}

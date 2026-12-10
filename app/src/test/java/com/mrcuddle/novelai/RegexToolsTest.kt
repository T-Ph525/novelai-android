package com.mrcuddle.novelai

import org.junit.Assert.assertEquals
import org.junit.Test

class RegexToolsTest {
    @Test fun replacesAllAndCounts() {
        assertEquals(RegexTools.Result(2, "x x"), RegexTools.run("cat cat", "cat", "x", emptySet(), false))
    }
    @Test fun captureGroups() {
        assertEquals("Doe, Jane", RegexTools.run("Jane Doe", "(\\w+) (\\w+)", "\$2, \$1", emptySet(), false).text)
    }
    @Test fun firstOnly() {
        assertEquals(RegexTools.Result(1, "x cat"), RegexTools.run("cat cat", "cat", "x", emptySet(), true))
    }
    @Test fun multilineAndIgnoreCase() {
        assertEquals("x\nx", RegexTools.run("CAT\ncat", "^cat$", "x", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE), false).text)
    }
    @Test fun noMatches() {
        assertEquals(RegexTools.Result(0, "abc"), RegexTools.run("abc", "z", "", emptySet(), false))
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsBadPattern() {
        RegexTools.run("abc", "[", "", emptySet(), false)
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsOversizedInput() {
        RegexTools.run("a".repeat(RegexTools.MAX_INPUT + 1), "a", "", emptySet(), false)
    }
}

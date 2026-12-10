package com.mrcuddle.novelai

internal object RegexTools {
    const val MAX_INPUT = 100_000
    const val MAX_PATTERN = 512
    const val MAX_REPLACEMENT = 256
    const val MAX_OUTPUT = 100_000

    data class Result(val matches: Int, val text: String)

    fun run(input: String, pattern: String, replacement: String, flags: Set<RegexOption>, firstOnly: Boolean): Result {
        require(input.length <= MAX_INPUT) { "Input is too long." }
        require(pattern.isNotEmpty() && pattern.length <= MAX_PATTERN) { "Enter a pattern of 1–512 characters." }
        require(replacement.length <= MAX_REPLACEMENT) { "Replacement is too long." }
        val matcher = Regex(pattern, flags).toPattern().matcher(input)
        val output = StringBuffer()
        var count = 0
        while (matcher.find()) {
            matcher.appendReplacement(output, replacement)
            count++
            require(output.length <= MAX_OUTPUT) { "Result is too long." }
            if (firstOnly) break
        }
        matcher.appendTail(output)
        require(output.length <= MAX_OUTPUT) { "Result is too long." }
        return Result(count, output.toString())
    }
}

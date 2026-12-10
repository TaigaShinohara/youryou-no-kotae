package com.taigashinohara.youryounokotae

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The confirm-flow guarantee (user instruction 2026-12-06): a trash
 * move must NEVER be reachable without its confirm sheet. The two
 * trash launchers are private, each is called from exactly one
 * place — its confirm sheet's action — and MediaStore's trash
 * request itself is created only inside the launchers (plus the
 * restore launcher). This test pins that structure against
 * MainActivity's source, so a future edit that adds a shortcut path
 * (a card button or a preview action calling a launcher directly)
 * fails here instead of shipping.
 *
 * The working directory of the test run is the app module dir (see
 * tools/run-unit-tests.sh), so the source is read relative to it.
 */
class TrashFlowStructureTest {

    private fun mainActivityCode(): String {
        val rel = "src/main/java/com/taigashinohara/youryounokotae/MainActivity.kt"
        val candidates = listOf(File(rel), File("app/$rel"), File("../app/$rel"))
        val file = candidates.firstOrNull { it.isFile }
            ?: throw AssertionError("MainActivity.kt not found from ${File(".").absolutePath}")
        return stripComments(file.readText())
    }

    /** Removes // and /* */ comments while leaving string literals
     *  intact, so comment mentions of the audited names cannot
     *  masquerade as call sites (and vice versa). */
    private fun stripComments(src: String): String {
        val out = StringBuilder(src.length)
        var i = 0
        var state = 0 // 0 code, 1 string, 2 line comment, 3 block comment
        while (i < src.length) {
            val c = src[i]
            val next = if (i + 1 < src.length) src[i + 1] else ' '
            when (state) {
                0 -> when {
                    c == '"' -> { state = 1; out.append(c) }
                    c == '/' && next == '/' -> { state = 2; out.append("  "); i++ }
                    c == '/' && next == '*' -> { state = 3; out.append("  "); i++ }
                    else -> out.append(c)
                }
                1 -> {
                    out.append(c)
                    if (c == '\\' && i + 1 < src.length) { out.append(src[i + 1]); i++ }
                    else if (c == '"') state = 0
                }
                2 -> {
                    if (c == '\n') { state = 0; out.append(c) } else out.append(' ')
                }
                3 -> {
                    if (c == '*' && next == '/') { state = 0; out.append("  "); i++ }
                    else out.append(if (c == '\n') '\n' else ' ')
                }
            }
            i++
        }
        return out.toString()
    }

    /** Body span (brace-matched) of each named function. Expression
     *  bodies without braces get an empty span at the declaration. */
    private fun functionSpans(code: String): Map<String, IntRange> {
        val decls = Regex("""fun\s+(\w+)\s*\(""").findAll(code).toList()
        val spans = mutableMapOf<String, IntRange>()
        for ((index, decl) in decls.withIndex()) {
            val name = decl.groupValues[1]
            val limit = if (index + 1 < decls.size) decls[index + 1].range.first else code.length
            val open = code.indexOf('{', decl.range.last).takeIf { it in 0 until limit } ?: -1
            if (open < 0) {
                spans[name] = decl.range.first..decl.range.first
                continue
            }
            var depth = 0
            var j = open
            while (j < code.length) {
                when (code[j]) {
                    '{' -> depth++
                    '}' -> { depth--; if (depth == 0) break }
                }
                j++
            }
            spans[name] = open..j
        }
        return spans
    }

    private fun occurrences(code: String, token: String): List<Int> {
        val out = mutableListOf<Int>()
        var from = 0
        while (true) {
            val at = code.indexOf(token, from)
            if (at < 0) return out
            out += at
            from = at + token.length
        }
    }

    @Test
    fun trashRequestIsCreatedOnlyInsideTheLaunchers() {
        val code = mainActivityCode()
        val spans = functionSpans(code)
        val calls = occurrences(code, "MediaStore.createTrashRequest(")
        assertEquals(
            "createTrashRequest must exist only in launchTrash / launchOmakase / launchUntrash",
            3, calls.size,
        )
        var trashIn = 0
        for (at in calls) {
            val owner = spans.entries.firstOrNull { at in it.value }?.key
            assertTrue(
                "createTrashRequest call at $at must be inside a launcher, was: $owner",
                owner in setOf("launchTrash", "launchOmakase", "launchUntrash"),
            )
            val argsTail = code.substring(at, minOf(at + 120, code.length))
            if (argsTail.contains(", true)")) {
                trashIn++
                assertTrue(
                    "a trash-in request must sit in launchTrash or launchOmakase, was: $owner",
                    owner in setOf("launchTrash", "launchOmakase"),
                )
            } else {
                assertTrue("the restore request must sit in launchUntrash", owner == "launchUntrash")
            }
        }
        assertEquals("exactly two trash-in requests (manual + omakase)", 2, trashIn)
        // Permanent deletion stays out of the app entirely (concept v3).
        assertFalse(code.contains("createDeleteRequest"))
    }

    @Test
    fun eachTrashLauncherIsCalledOnlyFromItsConfirmSheet() {
        val code = mainActivityCode()
        val spans = functionSpans(code)
        assertTrue("launchTrash must stay private", code.contains("private fun launchTrash("))
        assertTrue("launchOmakase must stay private", code.contains("private fun launchOmakase("))
        for ((launcher, sheetBuilder) in listOf(
            "launchTrash" to "buildConfirmContent",
            "launchOmakase" to "buildOmakaseContent",
        )) {
            val sheetSpan = spans[sheetBuilder]
            assertTrue("$sheetBuilder must exist", sheetSpan != null)
            val callSites = occurrences(code, "$launcher(")
                .filter { at -> !code.substring(0, at).endsWith("private fun ") }
            assertEquals("$launcher must have exactly one call site", 1, callSites.size)
            assertTrue(
                "$launcher may only be called from $sheetBuilder (its confirm sheet)",
                callSites[0] in sheetSpan!!,
            )
        }
    }
}

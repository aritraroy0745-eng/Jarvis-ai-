package com.example.ui.screens

/**
 * Pure JVM helper for parsing optional [BOX|Label|x1,y1,x2,y2] (0..1000 normalized)
 * HUD bounding-box tags out of Camera Vision AI responses so detected targets can be
 * highlighted cleanly on the viewfinder while keeping spoken text natural.
 */
data class HudDetectionBox(
    val label: String,
    val leftNorm: Float,
    val topNorm: Float,
    val rightNorm: Float,
    val bottomNorm: Float
)

data class ParsedVisionHudResult(
    val cleanDisplayText: String,
    val boxes: List<HudDetectionBox>
)

object VisionHudParser {

    private val boxRegex = Regex(
        """\[BOX\|([^|\]]+)\|\s*(\d{1,4})\s*,\s*(\d{1,4})\s*,\s*(\d{1,4})\s*,\s*(\d{1,4})\s*]""",
        RegexOption.IGNORE_CASE
    )

    fun buildHudScannerPrompt(userQuery: String): String {
        val base = userQuery.trim().ifBlank { "Describe surroundings, detect objects, and extract visible OCR text." }
        return """
$base

Also list up to 4 main detected objects with approximate normalized bounding boxes (0 to 1000) on separate lines at the very end using:
[BOX|Object Name|x1,y1,x2,y2]
        """.trim()
    }

    fun parse(rawOutput: String?): ParsedVisionHudResult {
        if (rawOutput.isNullOrBlank()) {
            return ParsedVisionHudResult(cleanDisplayText = "", boxes = emptyList())
        }
        val boxes = boxRegex.findAll(rawOutput).mapNotNull { m ->
            val label = m.groupValues[1].trim().ifBlank { "Target" }
            val x1 = (m.groupValues[2].toIntOrNull() ?: return@mapNotNull null).coerceIn(0, 1000) / 1000f
            val y1 = (m.groupValues[3].toIntOrNull() ?: return@mapNotNull null).coerceIn(0, 1000) / 1000f
            val x2 = (m.groupValues[4].toIntOrNull() ?: return@mapNotNull null).coerceIn(0, 1000) / 1000f
            val y2 = (m.groupValues[5].toIntOrNull() ?: return@mapNotNull null).coerceIn(0, 1000) / 1000f
            val left = minOf(x1, x2)
            val right = maxOf(x1, x2).coerceAtLeast(left + 0.08f).coerceAtMost(1f)
            val top = minOf(y1, y2)
            val bottom = maxOf(y1, y2).coerceAtLeast(top + 0.08f).coerceAtMost(1f)
            HudDetectionBox(label = label, leftNorm = left, topNorm = top, rightNorm = right, bottomNorm = bottom)
        }.take(6).toList()

        val clean = rawOutput.replace(boxRegex, "").replace(Regex("\n{3,}"), "\n\n").trim()
        return ParsedVisionHudResult(cleanDisplayText = clean, boxes = boxes)
    }
}

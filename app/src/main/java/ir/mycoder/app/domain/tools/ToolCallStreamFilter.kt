package ir.mycoder.app.domain.tools

/**
 * Streaming-safe filter: while the model streams, a JSON tool block must not leak into
 * the visible chat text. We hold back an unterminated fence and never emit tool payload.
 */
class ToolCallStreamFilter {

    private val buffer = StringBuilder()
    private var holding = false

    /** Returns the text that is safe to display right now. */
    fun feed(delta: String): String {
        buffer.append(delta)
        val out = StringBuilder()
        while (buffer.isNotEmpty()) {
            if (holding) {
                val close = buffer.indexOf("```")
                if (close < 0) return out.toString()
                buffer.delete(0, close + 3)
                holding = false
                continue
            }
            val at = buffer.indexOf("```")
            if (at < 0) {
                // keep a small tail in case a fence is split across deltas
                val keep = 3
                if (buffer.length > keep) {
                    out.append(buffer.substring(0, buffer.length - keep))
                    buffer.delete(0, buffer.length - keep)
                }
                return out.toString()
            }
            out.append(buffer.substring(0, at))
            val tagStart = at + 3
            val lineEnd = buffer.indexOf("\n", tagStart).let { if (it < 0) buffer.length else it }
            val tag = buffer.substring(tagStart, lineEnd).trim().lowercase()
            val isToolFence = tag.isEmpty() || tag.startsWith("json") || tag.startsWith("tool")
            if (isToolFence) {
                holding = true
            } else {
                out.append(buffer.substring(at, lineEnd))
                buffer.delete(0, lineEnd)
            }
        }
        return out.toString()
    }

    /** Anything still buffered (for example an unterminated fence) at stream end. */
    fun flushVisible(): String {
        val rest = buffer.toString()
        buffer.setLength(0)
        holding = false
        return if (rest.contains("```")) "" else rest
    }
}

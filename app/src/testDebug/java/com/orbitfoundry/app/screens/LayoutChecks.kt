package com.orbitfoundry.app.screens

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult

private const val MIN_TAP_DP = 40f

/** Layout problems that can be measured, as one line each. What needs an eye is in docs/ui-review.md. */
fun layoutProblems(root: SemanticsNode): List<String> {
    val problems = mutableListOf<String>()
    val density = root.layoutInfo.density.density

    fun visit(node: SemanticsNode) {
        val texts = textLayouts(node)
        if (texts.any(::isCut)) problems.add("text is cut off: \"${label(node)}\"")
        if (texts.any(::splitsAWord)) problems.add("a word is split over two lines: \"${label(node)}\"")
        val tappable = node.config.getOrNull(SemanticsActions.OnClick) != null
        // Touch bounds include the room Android adds around a small control.
        val width = node.touchBoundsInRoot.width / density
        val height = node.touchBoundsInRoot.height / density
        if (tappable && fullyShown(node) && (width < MIN_TAP_DP || height < MIN_TAP_DP)) {
            problems.add("small tap target ${width.toInt()}x${height.toInt()}dp: \"${label(node)}\"")
        }
        problems.addAll(overlaps(node))
        node.children.forEach(::visit)
    }

    visit(root)
    return problems
}

/** A control that is partly scrolled out of sight is not a small one. */
private fun fullyShown(node: SemanticsNode): Boolean =
    node.boundsInRoot.width >= node.size.width - 1 && node.boundsInRoot.height >= node.size.height - 1

private fun overlaps(parent: SemanticsNode): List<String> {
    val buttons = parent.children.filter { it.config.getOrNull(SemanticsActions.OnClick) != null }
    return buttons.flatMapIndexed { index, first ->
        buttons.drop(index + 1)
            .filter { first.boundsInRoot.deflate(1f).overlaps(it.boundsInRoot.deflate(1f)) }
            .map { "buttons overlap: \"${label(first)}\" and \"${label(it)}\"" }
    }
}

private fun textLayouts(node: SemanticsNode): List<TextLayoutResult> {
    val read = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return emptyList()
    val layouts = mutableListOf<TextLayoutResult>()
    read(layouts)
    return layouts
}

private fun isCut(layout: TextLayoutResult): Boolean =
    layout.didOverflowHeight || layout.multiParagraph.didExceedMaxLines ||
        (0 until layout.lineCount).any { layout.isLineEllipsized(it) }

private fun splitsAWord(layout: TextLayoutResult): Boolean {
    val text = layout.layoutInput.text.text
    return (0 until layout.lineCount - 1).any { line ->
        val end = layout.getLineEnd(line)
        end in 1 until text.length && text[end - 1].isLetter() && text[end].isLetter()
    }
}

private fun label(node: SemanticsNode): String {
    val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
    val description = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
    return (text ?: description ?: node.children.joinToString(" ") { label(it) }).take(60)
}

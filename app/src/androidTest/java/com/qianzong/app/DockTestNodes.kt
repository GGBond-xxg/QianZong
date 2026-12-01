package com.qianzong.app

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*

/** Native MIUIX owns its tab semantics; do not add competing clickable overlays for test tags. */
fun SemanticsNodeInteractionsProvider.onDockTab(index:Int):SemanticsNodeInteraction {
    val tag="tab$index"
    if(onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) return onNodeWithTag(tag)
    return onAllNodes(hasAnyAncestor(hasTestTag("miuixNavigation")) and
        SemanticsMatcher.expectValue(SemanticsProperties.Role,Role.Tab))[index]
}

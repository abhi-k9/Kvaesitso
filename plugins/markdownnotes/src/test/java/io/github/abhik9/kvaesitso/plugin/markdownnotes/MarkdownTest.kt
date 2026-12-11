package io.github.abhik9.kvaesitso.plugin.markdownnotes

import org.junit.Assert.*
import org.junit.Test

class MarkdownTest {
    @Test fun yamlTitleListsHeadingsAndInlineTags() {
        val note = readMarkdown(sequenceOf("---", "title: Travel Log", "tags:", "  - summer", "  - café", "---",
            "# My document", "## Rail tickets", "Reserved #travel/train"), "Plan.md")
        assertEquals("Travel Log", note.title)
        assertEquals(setOf("summer", "café", "travel/train"), note.tags)
        assertNotNull(note.rank("tickets #SUMMER", "Plan.md"))
        assertNotNull(note.rank("plan", "Plan.md"))
        assertNull(note.rank("reserved", "Plan.md"))
    }

    @Test fun fallbackTitleAndFences() {
        val note = readMarkdown(sequenceOf("~~~kotlin", "# ignored #code", "~~~", "# Useful", "## Setup"), "README.md")
        assertEquals("Useful", note.title)
        assertNull(note.rank("#code", "README.md"))
        assertNull(note.rank("  ", "README.md"))
        assertEquals("README", readMarkdown(emptySequence(), "README.md").title)
    }

    @Test fun inlineTagListAndRanking() {
        val note = readMarkdown(sequenceOf("---", "tags: [ideas, \"next\"]", "---", "# Alpha", "## Beta"), "A.md")
        assertEquals(setOf("ideas", "next"), note.tags)
        assertTrue(note.rank("alpha", "A.md")!! < note.rank("beta", "A.md")!!)
        assertNull(note.rank("alpha missing", "A.md"))
    }
}

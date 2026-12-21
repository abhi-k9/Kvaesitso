package io.github.abhik9.kvaesitso.plugin.markdownnotes

import org.junit.Assert.*
import org.junit.Test

class MarkdownTest {
    @Test fun yamlTitleListsHeadingsAndInlineTags() {
        val note = readMarkdown(sequenceOf("---", "title: Travel Log", "tags:", "  - summer", "  - café", "---",
            "# My document", "## Rail tickets", "Reserved #travel/train"), "Plan.md")
        assertEquals("Travel Log", note.title)
        assertEquals(setOf("summer", "café", "travel/train"), note.tags)
        assertNotNull(note.rank(queryWords("tickets #SUMMER"), "Plan.md"))
        assertNotNull(note.rank(queryWords("plan"), "Plan.md"))
        assertNull(note.rank(queryWords("reserved"), "Plan.md"))
    }

    @Test fun fallbackTitleAndFences() {
        val note = readMarkdown(sequenceOf("~~~kotlin", "# ignored #code", "~~~", "# Useful", "## Setup"), "README.md")
        assertEquals("Useful", note.title)
        assertNull(note.rank(queryWords("#code"), "README.md"))
        assertNull(note.rank(queryWords("  "), "README.md"))
        assertEquals("README", readMarkdown(emptySequence(), "README.md").title)
    }

    @Test fun inlineTagListAndRanking() {
        val note = readMarkdown(sequenceOf("---", "tags: [ideas, \"next\"]", "---", "# Alpha", "## Beta"), "A.md")
        assertEquals(setOf("ideas", "next"), note.tags)
        assertTrue(note.rank(queryWords("alpha"), "A.md")!! < note.rank(queryWords("beta"), "A.md")!!)
        assertNull(note.rank(queryWords("alpha missing"), "A.md"))
    }

    @Test fun headingSuffixPreservesLanguageNamesAndHandlesLongWhitespace() {
        val note = readMarkdown(sequenceOf("# Title" + " ".repeat(50000) + "###", "## C# ##"), "plan.md")
        assertEquals(listOf("Title", "C#"), note.headings)
    }

    @Test fun setextHeadingAndLiteralTrailingHash() {
        val note = readMarkdown(sequenceOf("Project plan", "============", "", "## C#", "", "Week one", "--------"), "plan.md")
        assertEquals("Project plan", note.title)
        assertEquals(listOf("Project plan", "C#", "Week one"), note.headings)
    }

}

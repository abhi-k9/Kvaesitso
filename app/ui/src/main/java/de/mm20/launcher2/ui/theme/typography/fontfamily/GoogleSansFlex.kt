package de.mm20.launcher2.ui.theme.typography.fontfamily

import de.mm20.launcher2.ui.R

fun GoogleSansFlex(settings: Map<String, Float>) = createVariableFontFamily(
    R.font.google_sans_flex,
    // Older themes may still contain the Grade axis removed in Google Sans Flex 5.
    settings - "GRAD",
)

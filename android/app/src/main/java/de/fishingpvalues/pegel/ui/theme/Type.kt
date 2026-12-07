package de.fishingpvalues.pegel.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Baseline M3 type scale; numbers everywhere use tabular figures so readings do not jitter. */
val PegelTypography = Typography()

/** The big live reading. Tabular figures, tight tracking, heavy enough to read from the couch. */
val ReadingStyle = TextStyle(
    fontSize = 88.sp,
    lineHeight = 88.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = (-2).sp,
    fontFeatureSettings = "tnum",
)

val TabularNumbers = "tnum"

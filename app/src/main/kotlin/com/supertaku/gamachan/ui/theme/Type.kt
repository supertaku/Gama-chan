package com.supertaku.gamachan.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.unit.sp

// SPEC.md section 5: text is at least 12sp. Material's smallest style is 11sp, so raise it.
val GamachanTypography = Typography().let { it.copy(labelSmall = it.labelSmall.copy(fontSize = 12.sp)) }

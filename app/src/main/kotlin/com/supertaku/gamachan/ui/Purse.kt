package com.supertaku.gamachan.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.ui.theme.Silver

/** An account as a small purse with a silver rim and a stitched seam. [color] is from `purseColor`. */
@Composable
fun Purse(
    name: String,
    note: String?,
    balance: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** A second figure under the balance, such as all that a card owes. */
    under: String? = null,
) {
    val shape = MaterialTheme.shapes.medium
    val touch = remember { MutableInteractionSource() }
    Column(
        modifier
            .givesWay(touch)
            .floating(shape, color)
            .clip(shape)
            .drawBehind { drawRect(Silver, size = Size(size.width, 5.dp.toPx())) }
            .clickable(touch, LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, top = 19.dp, end = 16.dp, bottom = 16.dp),
    ) {
        Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Color.White)
        if (note != null) {
            Text(note, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.88f))
        }
        // Keeps the balances of two purses side by side on one line.
        Spacer(Modifier.weight(1f))
        Spacer(
            Modifier.padding(top = 14.dp, bottom = 10.dp).fillMaxWidth().height(2.dp).drawBehind {
                drawLine(
                    color = Color.White.copy(alpha = 0.34f),
                    start = Offset(0f, size.height / 2),
                    end = Offset(size.width, size.height / 2),
                    strokeWidth = size.height,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
                )
            },
        )
        Text(balance, style = MaterialTheme.typography.titleLarge, color = Color.White)
        if (under != null) {
            Text(under, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.88f))
        }
    }
}

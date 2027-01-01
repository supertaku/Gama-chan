package com.supertaku.gamachan.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.ui.theme.Silver

/** Also the corners of the purse. */
internal val CORNER = 22.dp

/**
 * An account as a small purse with a silver rim and a stitched seam, with the mark of its bank. [look] is from
 * `purseLook`. With no [onClick] it is only read, as on the account's own page.
 */
@Composable
fun Purse(
    name: String,
    note: String?,
    balance: String,
    look: PurseLook,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** A second figure under the balance, such as all that a card owes. */
    under: String? = null,
) {
    val shape = RoundedCornerShape(CORNER)
    val touch = remember { MutableInteractionSource() }
    Box(
        modifier
            .givesWay(touch)
            .floating(shape, Color.Transparent)
            .then(
                look.art?.let { Modifier.clip(shape).leather(it) }
                    ?: Modifier.rimmed(look.leather, CORNER, Silver, 5.dp).clip(shape),
            )
            .then(
                if (onClick == null) {
                    Modifier.semantics(mergeDescendants = true) {}
                } else {
                    Modifier.clickable(touch, LocalIndication.current, role = Role.Button, onClick = heard(Sound.ACCOUNT, onClick))
                },
            ),
        propagateMinConstraints = true,
    ) {
        Box(Modifier.padding(top = 15.dp, end = 14.dp), Alignment.TopEnd) { BankMark(name) }
        val seam = if (look.art == null) Modifier.stitched(look.thread) else Modifier.sewn(look.thread)
        PurseWords(name, note, balance, seam, under)
    }
}

@Composable
private fun PurseWords(name: String, note: String?, balance: String, seam: Modifier, under: String?) {
    val small = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
    Column(Modifier.padding(start = 16.dp, top = 19.dp, end = 16.dp, bottom = 16.dp)) {
        Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Color.White)
        if (note != null) {
            Text(note, style = small, color = Color.White.copy(alpha = 0.88f))
        }
        // Keeps the balances of two purses side by side on one line.
        Spacer(Modifier.weight(1f))
        Spacer(
            Modifier
                .padding(top = 14.dp, bottom = 13.dp)
                .fillMaxWidth()
                .height(2.dp)
                .then(seam),
        )
        Text(
            balance,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 23.sp, letterSpacing = (-0.5).sp),
            color = Color.White,
        )
        if (under != null) {
            Text(under, style = small, color = Color.White.copy(alpha = 0.88f))
        }
    }
}

/**
 * The card of a bank at the top of an account's own page, with what a purse says. The words stay on its calm left side.
 * It is only read.
 */
@Composable
fun WideCard(name: String, note: String?, balance: String, look: PurseLook, modifier: Modifier = Modifier, under: String? = null) {
    val art = look.art ?: return
    val shape = RoundedCornerShape(CORNER)
    Box(
        modifier
            .floating(shape, Color.Transparent)
            .clip(shape)
            .wideCard(art)
            .semantics(mergeDescendants = true) {},
        propagateMinConstraints = true,
    ) {
        if (look.bank != null && art.ink != null) {
            Box(Modifier.padding(top = 21.dp, end = 18.dp), Alignment.TopEnd) { PrintedMark(look.bank, art.ink, Alignment.TopEnd) }
        }
        val small = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
        Column(
            Modifier
                .padding(start = 18.dp, top = 18.dp, bottom = 16.dp)
                // It is given the whole width as the least it may have, so that is taken off first.
                .wrapContentWidth(Alignment.Start)
                .fillMaxWidth(CALM),
        ) {
            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Color.White)
            if (note != null) Text(note, style = small, color = Color.White.copy(alpha = 0.9f))
            Spacer(Modifier.height(14.dp))
            Spacer(Modifier.weight(1f))
            FittedBalance(balance, MaterialTheme.typography.headlineMedium.copy(letterSpacing = (-0.5).sp))
            if (under != null) Text(under, style = small, color = Color.White.copy(alpha = 0.9f))
        }
    }
}

/** The part of a wide card, from the left, that is kept calm for words. */
private const val CALM = 0.6f

/** A balance on one line, which gets smaller when it is too long for its place. */
@Composable
internal fun FittedBalance(balance: String, style: TextStyle, modifier: Modifier = Modifier) {
    Text(
        balance,
        modifier,
        style = style,
        color = Color.White,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
    )
}

package com.supertaku.gamachan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.theme.IOweLook
import com.supertaku.gamachan.ui.theme.OwedToMeLook
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

internal val TileShape = RoundedCornerShape(15.dp)

/** The pale background of a category's tile: a little of its colour on the card. */
@Composable
fun CategoryLook.tile(): Color = color.copy(alpha = 0.17f).compositeOver(MaterialTheme.colorScheme.surfaceContainer)

/** What is drawn on that tile: the colour, darker in light mode and lighter in dark. */
@Composable
fun CategoryLook.onTile(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f).compositeOver(color)

/** By which starting category it is, so that it keeps its icon and colour under another name. */
val AccountRow.look: CategoryLook
    get() = CategoryLook.of(starter ?: name).let { if (it == CategoryLook.OTHER && kind == AccountKind.INCOME) CategoryLook.SALARY else it }

/** The look of every category, by id. */
fun Book.looks(): Map<Long, CategoryLook> =
    accounts.filter { it.kind == AccountKind.EXPENSE || it.kind == AccountKind.INCOME }.associate { it.id to it.look }

/** The icon of a category. It says nothing by itself: the name stands beside it. */
@Composable
fun CategoryTile(look: CategoryLook, modifier: Modifier = Modifier) {
    Box(modifier.size(46.dp).background(look.tile(), TileShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(look.icon), contentDescription = null, Modifier.size(24.dp), tint = look.onTile())
    }
}

/** A tile with one of the moving icons, at rest. */
@Composable
fun LiveTile(icon: LiveIcon, look: CategoryLook) {
    Box(Modifier.size(46.dp).background(look.tile(), TileShape), contentAlignment = Alignment.Center) {
        LiveIcon(icon, { 1f }, look.onTile())
    }
}

/** The first letter of a name. It says nothing by itself: the name stands beside it. */
@Composable
internal fun LetterTile(
    name: String,
    color: Color = MaterialTheme.colorScheme.primaryContainer,
    onColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    Box(
        Modifier.size(46.dp).background(color, TileShape).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(name.trim().take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = onColor)
    }
}

/** Someone there is a loan with: their initial, in the colour of the side they are on. */
@Composable
fun PersonTile(person: AccountRow) {
    val look = if (person.kind == AccountKind.I_OWE) IOweLook else OwedToMeLook
    LetterTile(person.name, look.tile(), look.onTile())
}

/** The month over the day, and the year when it is needed. A screen reader hears "Jan 8". */
@Composable
fun DateTile(date: LocalDate, today: LocalDate, color: Color, onColor: Color, modifier: Modifier = Modifier) {
    val spoken = shortDay(date, today)
    Column(
        modifier
            .sizeIn(minWidth = 46.dp, minHeight = 46.dp)
            .background(color, TileShape)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .clearAndSetSemantics { text = AnnotatedString(spoken) },
        // The two lines stand a little closer than the font would have them.
        verticalArrangement = Arrangement.spacedBy((-1.4).dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val month = date.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
        Text(month, style = MaterialTheme.typography.labelSmall.copy(lineHeight = 13.2.sp), color = onColor)
        Text(
            date.dayOfMonth.toString(),
            style = MaterialTheme.typography.titleMedium.copy(lineHeight = 19.8.sp, letterSpacing = 0.sp),
            color = onColor,
        )
        if (needsYear(date, today)) {
            Text(date.year.toString(), style = MaterialTheme.typography.labelSmall, color = onColor)
        }
    }
}

/**
 * One line of a card, tapped to act on it: a tile, a name with its amount, and a note under them. [bar] is a
 * `GrowBar` between the two, for a budget or a goal. With no [onClick] it is only read.
 */
@Composable
fun ItemRow(
    name: String,
    note: String,
    amount: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    amountColor: Color = LocalContentColor.current,
    noteColor: Color = softer(),
    sound: Sound = Sound.OPEN,
    bar: (@Composable () -> Unit)? = null,
    tile: @Composable () -> Unit,
) {
    val line = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(
                if (onClick == null) {
                    Modifier.semantics(mergeDescendants = true) {}
                } else {
                    Modifier.clickable(onClick = heard(sound, onClick))
                },
            )
            .heightIn(min = 62.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tile()
        val room = if (bar == null) PaddingValues(top = 10.dp, bottom = 8.dp) else PaddingValues(top = 11.dp, bottom = 9.dp)
        Column(Modifier.weight(1f).padding(room)) {
            // The amount moves to its own line when the name or the letters are too large for one.
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    name,
                    style = line,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(end = 10.dp),
                )
                if (amount.isNotEmpty()) {
                    Text(
                        amount,
                        style = line,
                        fontWeight = FontWeight.Bold,
                        color = amountColor,
                    )
                }
            }
            if (bar != null) Box(Modifier.padding(vertical = 7.dp)) { bar() }
            if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall, color = noteColor)
        }
    }
}

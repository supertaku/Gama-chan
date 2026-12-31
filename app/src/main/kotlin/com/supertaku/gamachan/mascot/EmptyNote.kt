package com.supertaku.gamachan.mascot

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.rise

/**
 * What a list says while there is nothing in it, with Gama-chan over it. He does [clip] once and then rests. For
 * screens without another Gama-chan only: there is one at a time.
 */
@Composable
fun EmptyNote(book: Book, text: String, clip: Clip, tag: String, modifier: Modifier = Modifier) {
    val player = remember { MascotPlayer(book.settings.mascot.size) }
    val sounds = LocalSounds.current
    LaunchedEffect(player) { player.play(clip) }
    FloatingCard(modifier.rise(0), padding = PaddingValues(start = 20.dp, top = 6.dp, end = 20.dp, bottom = 22.dp)) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            MascotPicture(
                player.stage,
                player::ended,
                Modifier
                    // The coins and hearts of a clip have room over his head, which is empty most of the time.
                    .offset(y = 6.dp)
                    .size(128.dp)
                    .clearAndSetSemantics {}
                    .clickable(remember { MutableInteractionSource() }, null) {
                        sounds.play(Sound.MASCOT)
                        player.play(Clip.POKED)
                    },
            )
            Text(
                text,
                Modifier.testTag(tag),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

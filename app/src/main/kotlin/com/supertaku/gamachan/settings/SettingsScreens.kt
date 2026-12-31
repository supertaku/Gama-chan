package com.supertaku.gamachan.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.files.FilesPage
import com.supertaku.gamachan.files.lastBackupText
import com.supertaku.gamachan.plan.MoneyField
import com.supertaku.gamachan.setup.PayFields
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.SwitchRow
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.softer
import java.time.format.TextStyle
import java.util.Locale

/** What the gear on Home opens. Each card is one group of rows. */
@Composable
fun SettingsScreen(
    book: Book,
    preferences: Preferences,
    onGuide: () -> Unit,
    onOpen: (Form) -> Unit,
    onFiles: (FilesPage) -> Unit,
    /** Whether the phone has a screen lock for the app lock to ask with. */
    phoneSecured: Boolean,
    onLock: (Boolean) -> Unit,
    onMute: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val sounds = LocalSounds.current
    FormScreen(
        title = stringResource(R.string.settings),
        tag = "screen_Settings",
        message = null,
        onClose = onClose,
        onSave = null,
        carded = false,
    ) {
        FloatingCard {
            CardHeading(stringResource(R.string.settings_money))
            SettingRow(R.string.pay_title, scheduleText(book.settings.paySchedule), "settings_payday") {
                onOpen(Form.PaySetting(book.settings.paySchedule.toSetupDraft()))
            }
            SettingRow(R.string.sum_cushion, formatPesos(book.settings.cushion), "settings_cushion") {
                onOpen(Form.Cushion(cushionText(book.settings.cushion)))
            }
            val showing = book.accounts.count { it.isCategory && !it.hidden }
            SettingRow(
                R.string.settings_categories,
                pluralStringResource(R.plurals.categories, showing, showing),
                "settings_categories",
            ) { onOpen(Form.Categories) }
        }
        FloatingCard {
            CardHeading(stringResource(R.string.settings_look))
            Column(Modifier.padding(top = 4.dp, bottom = 9.dp)) {
            }
            Column(Modifier.padding(top = 4.dp, bottom = 9.dp)) {
                Choice(
                    label = stringResource(R.string.settings_theme),
                    options = Theme.entries,
                    selected = preferences.theme,
                    name = { stringResource(it.label) },
                    tag = { "theme_${it.name}" },
                    onPick = {
                        if (it != preferences.theme) sounds.play(Sound.THEME)
                        preferences.theme = it
                    },
                )
            }
            SwitchRow(
                title = stringResource(R.string.settings_shake),
                note = stringResource(R.string.settings_shake_note),
                checked = preferences.shake,
                onChange = { preferences.shake = it },
                modifier = Modifier.testTag("settings_shake").padding(vertical = 9.dp),
            )
            SwitchRow(
                title = stringResource(R.string.settings_sounds),
                note = stringResource(R.string.settings_sounds_note),
                checked = preferences.sounds,
                onChange = {
                    preferences.sounds = it
                    if (it) sounds.play(Sound.SETTINGS)
                },
                modifier = Modifier.testTag("settings_sounds").padding(vertical = 9.dp),
            )
        }
        FloatingCard {
            CardHeading(stringResource(R.string.settings_help))
            SettingRow(R.string.guide_open, stringResource(R.string.guide_open_note), "settings_guide", onGuide)
        }
        FloatingCard {
            CardHeading(stringResource(R.string.settings_privacy))
            val on = book.settings.appLock
            SwitchRow(
                title = stringResource(R.string.lock_title),
                note = stringResource(
                    when {
                        phoneSecured -> R.string.lock_note
                        on -> R.string.lock_note_paused
                        else -> R.string.lock_note_none
                    },
                ),
                checked = on,
                onChange = onLock,
                modifier = Modifier.testTag("settings_lock").padding(vertical = 9.dp),
            )
        }
        FloatingCard {
            CardHeading(stringResource(R.string.settings_backup))
            SettingRow(R.string.backup_title, lastBackupText(book.settings.lastBackupOn), "settings_backup") {
                onFiles(FilesPage.BACKUP)
            }
            SettingRow(R.string.settings_restore, stringResource(R.string.settings_restore_note), "settings_restore") {
                onFiles(FilesPage.RESTORE)
            }
            SettingRow(R.string.export_title, stringResource(R.string.settings_export_note), "settings_export") {
                onFiles(FilesPage.EXPORT)
            }
        }
        FloatingCard {
            CardHeading(stringResource(R.string.app_name))
            SwitchRow(
                title = stringResource(R.string.settings_jokes),
                note = stringResource(R.string.settings_jokes_note),
                checked = !book.settings.jokesMuted,
                onChange = { onMute(!it) },
                modifier = Modifier.testTag("settings_jokes").padding(vertical = 9.dp),
            )
        }
    }
}

private val Theme.label: Int
    get() = when (this) {
        Theme.PHONE -> R.string.theme_phone
        Theme.LIGHT -> R.string.theme_light
        Theme.DARK -> R.string.theme_dark
    }

private val AccountRow.isCategory: Boolean get() = kind == AccountKind.EXPENSE || kind == AccountKind.INCOME

@Composable
private fun SettingRow(title: Int, value: String, tag: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 62.dp)
            .padding(vertical = 9.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 14.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(value, style = MaterialTheme.typography.bodySmall, color = softer())
        }
        LiveIcon(LiveIcons.Chevron, { 1f }, softer(), Modifier.graphicsLayer { rotationZ = -90f }, size = 20.dp)
    }
}

/** When pay is expected, in a few words. */
@Composable
private fun scheduleText(schedule: PaySchedule): String = when (schedule) {
    is PaySchedule.Irregular -> stringResource(R.string.pay_irregular)
    is PaySchedule.Weekly ->
        stringResource(R.string.settings_weekly, schedule.day.getDisplayName(TextStyle.FULL, Locale.ENGLISH))
    is PaySchedule.Monthly -> {
        val only = schedule.days.singleOrNull()
        if (only == null) {
            stringResource(R.string.pay_twice_a_month)
        } else {
            stringResource(R.string.settings_monthly, only)
        }
    }
}

/** When pay is expected: the same fields as in first-run setup. */
@Composable
fun PaySettingScreen(
    form: Form.PaySetting,
    message: String?,
    onChange: (Form.PaySetting) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    FormScreen(
        title = stringResource(R.string.pay_title),
        tag = "screen_PaySetting",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = form.draft != form.start,
        carded = false,
    ) {
        PayFields(form.draft) { onChange(form.copy(draft = it)) }
        Text(
            stringResource(R.string.settings_pay_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** What to always keep out of safe to spend. */
@Composable
fun CushionScreen(
    form: Form.Cushion,
    message: String?,
    onChange: (Form.Cushion) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    FormScreen(
        title = stringResource(R.string.sum_cushion),
        tag = "screen_Cushion",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = form.amount != form.start,
    ) {
        Text(stringResource(R.string.settings_cushion_note))
        MoneyField(form.amount, R.string.field_amount, "cushion") { onChange(form.copy(amount = it)) }
    }
}

/** Every category, to rename, hide or show again. */
@Composable
fun CategoriesScreen(book: Book, onOpen: (Form) -> Unit, onClose: () -> Unit) {
    val (hidden, showing) = book.accounts.filter { it.isCategory }.partition { it.hidden }
    val (income, spending) = showing.partition { it.kind == AccountKind.INCOME }

    @Composable
    fun Group(title: Int, rows: List<AccountRow>) {
        if (rows.isEmpty()) return
        FloatingCard {
            CardHeading(stringResource(title))
            rows.forEach { category ->
                ItemRow(
                    name = category.name,
                    note = if (category.neverFlexible) stringResource(R.string.category_fixed) else "",
                    amount = "",
                    onClick = { onOpen(Form.Category(category.toCategoryDraft())) },
                    modifier = Modifier.testTag("category_row_${category.id}"),
                ) { CategoryTile(category.look) }
            }
        }
    }

    FormScreen(
        title = stringResource(R.string.settings_categories),
        tag = "screen_Categories",
        message = null,
        onClose = onClose,
        onSave = null,
        carded = false,
    ) {
        Group(R.string.categories_spending, spending)
        Group(R.string.type_income, income)
        Group(R.string.categories_hidden, hidden)
        FilledTonalButton(
            { onOpen(Form.Category(CategoryDraft())) },
            Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("add_category"),
        ) {
            Text(stringResource(R.string.category_add))
        }
    }
}

/** A category, new or being changed. */
@Composable
fun CategoryScreen(
    form: Form.Category,
    book: Book,
    message: String?,
    onChange: (Form.Category) -> Unit,
    onSave: () -> Unit,
    /** True to hide it, false to show it again. */
    onHide: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val draft = form.draft
    val resources = LocalResources.current
    fun change(next: CategoryDraft) = onChange(form.copy(draft = next))

    FormScreen(
        title = stringResource(if (draft.id == 0L) R.string.category_new else R.string.category_edit),
        tag = "screen_Category",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = draft != form.start,
    ) {
        if (draft.id == 0L) {
            Choice(
                label = null,
                options = listOf(false, true),
                selected = draft.income,
                name = { resources.getString(if (it) R.string.type_income else R.string.categories_spending) },
                tag = { if (it) "category_income" else "category_spending" },
                onPick = { change(draft.copy(income = it)) },
            )
        }
        OutlinedTextField(
            value = draft.name,
            onValueChange = { change(draft.copy(name = it.take(30))) },
            label = { Text(stringResource(R.string.planned_name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            modifier = Modifier.fillMaxWidth().testTag("category_name"),
        )
        if (!draft.income) {
            SwitchRow(
                title = stringResource(R.string.category_fixed),
                note = stringResource(R.string.category_fixed_note),
                checked = draft.fixed,
                onChange = { change(draft.copy(fixed = it)) },
                modifier = Modifier.testTag("category_fixed"),
            )
        }
        val saved = book.accounts.find { it.id == draft.id }
        if (saved != null) {
            Text(
                stringResource(if (saved.hidden) R.string.category_hidden_note else R.string.category_hide_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton({ onHide(!saved.hidden) }, Modifier.heightIn(min = 48.dp).testTag("hide_category")) {
                Text(stringResource(if (saved.hidden) R.string.category_show else R.string.category_hide))
            }
        }
    }
}

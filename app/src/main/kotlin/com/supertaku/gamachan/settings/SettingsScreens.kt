package com.supertaku.gamachan.settings

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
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
import com.supertaku.gamachan.data.hasMoneyAccount
import com.supertaku.gamachan.data.CategoryUse
import com.supertaku.gamachan.data.MoveTo
import com.supertaku.gamachan.data.OwnName
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.data.isCategory
import com.supertaku.gamachan.data.isRandom
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.entry.AccountChoice
import com.supertaku.gamachan.entry.DeleteButton
import com.supertaku.gamachan.files.FilesPage
import com.supertaku.gamachan.files.lastBackupText
import com.supertaku.gamachan.goals.keptChoices
import com.supertaku.gamachan.history.label
import com.supertaku.gamachan.history.ownName
import com.supertaku.gamachan.plan.MoneyField
import com.supertaku.gamachan.setup.PayFields
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.FilledTonalButton
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.SwitchRow
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.heard
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.spot
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.troubled
import java.time.format.TextStyle
import java.util.Locale

/** What the gear on Home opens. Each card is one group of rows. */
@Composable
fun SettingsScreen(
    book: Book,
    preferences: Preferences,
    onOpen: (Form) -> Unit,
    onFiles: (FilesPage) -> Unit,
    /** Whether the phone has a screen lock for the app lock to ask with. */
    phoneSecured: Boolean,
    onLock: (Boolean) -> Unit,
    onMute: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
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
                onOpen(Form.PaySetting(book.toPayDraft()))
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
            CardHeading(stringResource(R.string.reminders_title))
            val reminders = rememberReminders()
            SettingRow(
                R.string.settings_reminders,
                stringResource(if (reminders.on) R.string.settings_reminders_on else R.string.settings_reminders_off),
                "settings_reminders",
                reminders.change,
            )
            if (stopsReminders(Build.MANUFACTURER)) {
                val context = LocalContext.current
                SettingRow(R.string.reminders_keep, stringResource(R.string.reminders_autostart), "settings_autostart") {
                    openAutostart(context)
                }
            }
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
            CardHeading(stringResource(R.string.settings_look))
            SwitchRow(
                title = stringResource(R.string.settings_shake),
                note = stringResource(R.string.settings_shake_note),
                checked = preferences.shake,
                onChange = { preferences.shake = it },
                modifier = Modifier.testTag("settings_shake").padding(vertical = 9.dp),
            )
            SettingRow(R.string.settings_sounds, soundsText(preferences), "settings_sounds") { onOpen(Form.Sounds) }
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
            CardHeading(stringResource(R.string.settings_help))
            SettingRow(R.string.guide_title, stringResource(R.string.guide_open_note), "settings_guide") { onOpen(Form.Guide(fromSettings = true)) }
            SettingRow(R.string.map_title, stringResource(R.string.map_open_note), "settings_map") { onOpen(Form.MoneyMap) }
        }
        FloatingCard {
            CardHeading(stringResource(R.string.app_name))
            SettingRow(R.string.id_title, stringResource(R.string.id_open_note), "settings_id") { onOpen(Form.MascotId) }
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

/** Which sounds are on, in a few words. */
@Composable
private fun soundsText(preferences: Preferences): String = stringResource(
    when {
        preferences.iconSounds && preferences.buttonSounds -> R.string.settings_sounds_all
        preferences.iconSounds -> R.string.settings_sounds_icons
        preferences.buttonSounds -> R.string.settings_sounds_buttons
        else -> R.string.settings_sounds_none
    },
)

/** The sounds of icons and of buttons, each with a switch of its own. */
@Composable
fun SoundsScreen(preferences: Preferences, onClose: () -> Unit) {
    val sounds = LocalSounds.current
    FormScreen(
        title = stringResource(R.string.settings_sounds),
        tag = "screen_Sounds",
        message = null,
        onClose = onClose,
        onSave = null,
        carded = false,
    ) {
        FloatingCard {
            SwitchRow(
                title = stringResource(R.string.settings_icon_sounds),
                note = stringResource(R.string.settings_icon_sounds_note),
                checked = preferences.iconSounds,
                onChange = {
                    preferences.iconSounds = it
                    if (it) sounds.play(Sound.SETTINGS)
                },
                modifier = Modifier.testTag("settings_icon_sounds").padding(vertical = 9.dp),
            )
            SwitchRow(
                title = stringResource(R.string.settings_button_sounds),
                note = stringResource(R.string.settings_button_sounds_note),
                checked = preferences.buttonSounds,
                onChange = { preferences.buttonSounds = it },
                modifier = Modifier.testTag("settings_button_sounds").padding(vertical = 9.dp),
            )
            Text(
                stringResource(R.string.settings_sounds_note),
                Modifier.padding(bottom = 9.dp),
                style = MaterialTheme.typography.bodySmall,
                color = softer(),
            )
        }
    }
}

/** Phones by this maker stop what an app does by itself, unless its Autostart is turned on. */
internal fun stopsReminders(maker: String): Boolean = maker.lowercase() in setOf("xiaomi", "redmi", "poco")

/** The phone's own list of what may start by itself, or else its page of this app. */
private fun openAutostart(context: Context) {
    val list = ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
    try {
        context.startActivity(Intent().setComponent(list))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(appSettings(context))
    } catch (_: SecurityException) {
        context.startActivity(appSettings(context))
    }
}

@Composable
private fun SettingRow(title: Int, value: String, tag: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = heard(Sound.OPEN, onClick))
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
        val last = stringResource(R.string.pay_last_day).lowercase()
        val days = schedule.days.sorted().map { if (it == 31) last else ordinal(it) }
        val said = if (days.size < 2) days.first() else days.dropLast(1).joinToString() + " and " + days.last()
        stringResource(R.string.settings_monthly, said)
    }
}

/** When pay is expected: the same fields as in first-run setup. */
@Composable
fun PaySettingScreen(
    form: Form.PaySetting,
    book: Book,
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
        FloatingCard(padding = PaddingValues(20.dp), spacing = 14.dp) {
            if (book.hasMoneyAccount()) {
                AccountChoice(R.string.pay_goes_into, book.keptChoices(), form.draft.payInto, "pay_account") {
                    onChange(form.copy(draft = form.draft.copy(payInto = it)))
                }
            } else {
                Text(stringResource(R.string.pay_no_account), Modifier.testTag("pay_no_account"))
            }
            MoneyField(form.draft.usualPay, R.string.usual_pay, "usual_pay", Spot.USUAL_PAY) {
                onChange(form.copy(draft = form.draft.copy(usualPay = it)))
            }
            Text(
                stringResource(R.string.usual_pay_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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

/** Every category, to rename, hide or delete, and what the app adds by itself, to rename. */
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
        FloatingCard {
            CardHeading(stringResource(R.string.categories_own))
            OwnName.entries.forEach { own ->
                val name = ownName(book, own)
                ItemRow(
                    name = name,
                    note = "",
                    amount = "",
                    onClick = { onOpen(Form.OwnNaming(own, name)) },
                    modifier = Modifier.testTag("own_${own.name}"),
                ) { CategoryTile(CategoryLook.OTHER) }
            }
        }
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
    /** Where its records go. Null when nothing uses it. */
    onDelete: (MoveTo?) -> Unit,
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
            isError = troubled(Spot.NAME),
            modifier = Modifier.spot(Spot.NAME).fillMaxWidth().testTag("category_name"),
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
            val use = remember(book, saved) { book.useOf(saved) }
            if (use.entries == 0 && use.bills == 0) {
                val text = if (use.budget) R.string.category_delete_budget else R.string.category_delete_text
                DeleteButton(R.string.category_delete_title, text) { onDelete(null) }
            } else {
                MoveAndDelete(saved, use, book, onDelete)
            }
        }
    }
}

/** Says what uses the category and asks where that goes. Nothing is picked for the owner. */
@Composable
private fun MoveAndDelete(category: AccountRow, use: CategoryUse, book: Book, onDelete: (MoveTo?) -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    // The id of another category, or 0 for a Random that is still to be made.
    var target by rememberSaveable { mutableStateOf<Long?>(null) }
    TextButton({ asking = true }, Modifier.heightIn(min = 48.dp).testTag("delete")) {
        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
    }
    if (!asking) return

    val random = book.accounts.find { it.kind == category.kind && it.isRandom }
    val others = book.accounts.filter { it.kind == category.kind && !it.hidden && it.id != category.id && !it.isRandom }
    val options = listOfNotNull((random?.id ?: 0L).takeIf { it != category.id }) + others.map { it.id }
    AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.category_delete_named, category.name)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val what = listOfNotNull(
                    pluralStringResource(R.plurals.uses_entries, use.entries, use.entries).takeIf { use.entries > 0 },
                    pluralStringResource(R.plurals.uses_bills, use.bills, use.bills).takeIf { use.bills > 0 },
                )
                Text(what.joinToString("\n"), fontWeight = FontWeight.SemiBold)
                Choice(
                    label = stringResource(R.string.category_move_to),
                    options = options,
                    selected = target,
                    name = { id ->
                        book.accounts.find { it.id == id }?.name ?: stringResource(R.string.category_random)
                    },
                    tag = { "move_to_$it" },
                    onPick = { target = it },
                )
                Text(stringResource(R.string.category_move_note))
                if (use.budget) Text(stringResource(R.string.category_move_budget))
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    asking = false
                    onDelete(if (target == 0L || target == random?.id) MoveTo.Random else target?.let(MoveTo::Other))
                },
                enabled = target != null,
                modifier = Modifier.testTag("confirm_delete"),
                sound = Sound.DELETE,
            ) { Text(stringResource(R.string.category_move_delete)) }
        },
        dismissButton = {
            TextButton({ asking = false }, sound = Sound.CLOSE) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** Another name for what the app adds by itself, such as fees. */
@Composable
fun OwnNameScreen(
    form: Form.OwnNaming,
    message: String?,
    onChange: (Form.OwnNaming) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    FormScreen(
        title = stringResource(R.string.category_edit),
        tag = "screen_OwnName",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = form.name != form.start,
    ) {
        OutlinedTextField(
            value = form.name,
            onValueChange = { onChange(form.copy(name = it.take(30))) },
            label = { Text(stringResource(R.string.planned_name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            isError = troubled(Spot.NAME),
            modifier = Modifier.spot(Spot.NAME).fillMaxWidth().testTag("own_name"),
        )
        Text(
            stringResource(R.string.own_name_note, stringResource(form.own.label)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

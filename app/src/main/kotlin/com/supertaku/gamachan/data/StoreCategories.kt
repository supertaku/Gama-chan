package com.supertaku.gamachan.data

import com.supertaku.gamachan.budgets.NONE
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind

// What the store saves: categories, and the names of what the app adds by itself.

/** What would have to go elsewhere if a category were deleted. */
data class CategoryUse(val entries: Int, val bills: Int, val budget: Boolean) {
    val used: Boolean get() = entries > 0 || bills > 0 || budget
}

/** Where the records of a deleted category go: into Random, or into another one. */
sealed interface MoveTo {
    data object Random : MoveTo


    data class Other(val categoryId: Long) : MoveTo
}

/**
 * How the category for what has none is known. For spending it is called None, as its budget is, and was called Random
 * before. The one for income has a name of its own, as every category does.
 */
private const val RANDOM = "Random"
private const val RANDOM_INCOME = "Random income"

internal val AccountKind.isCategory: Boolean get() = this == AccountKind.EXPENSE || this == AccountKind.INCOME

val AccountRow.isCategory: Boolean get() = kind.isCategory

/** Whether this is where records without another place go. The owner may have renamed it. */
val AccountRow.isRandom: Boolean get() = kind.isCategory && isStarter(RANDOM)

internal data class Category(val name: String, val kind: AccountKind, val neverFlexible: Boolean = false)

internal const val FAMILY = "Family"

internal val STARTING_CATEGORIES = listOf(
    Category("Food", AccountKind.EXPENSE),
    Category("Transport", AccountKind.EXPENSE),
    Category("Bills", AccountKind.EXPENSE, neverFlexible = true),
    Category("Home", AccountKind.EXPENSE),
    Category(FAMILY, AccountKind.EXPENSE, neverFlexible = true),
    Category("Health", AccountKind.EXPENSE),
    Category("Shopping", AccountKind.EXPENSE),
    Category("Fun", AccountKind.EXPENSE),
    Category("Salary", AccountKind.INCOME),
)

/** Adds a category of the owner's own. [fixed] keeps it out of usual spending, like bills. */
fun Store.addCategory(kind: AccountKind, name: String, fixed: Boolean): Account = database.runInTransaction<Account> {
    requireCategoryKind(kind)
    requireFreeCategoryName(name, except = null)
    addAccount(kind, name.trim(), neverFlexible = fixed && kind == AccountKind.EXPENSE)
}

/** Renames a category or changes whether it is [fixed]. Its entries stay with it. */
fun Store.changeCategory(id: Long, name: String, fixed: Boolean) {
    database.runInTransaction {
        val old = category(id)
        requireFreeCategoryName(name, except = id)
        dao.update(old.copy(name = name.trim(), neverFlexible = fixed && old.kind == AccountKind.EXPENSE))
    }
}

/** Stops offering a category for new entries, or offers it again. Nothing recorded with it changes. */
fun Store.hideCategory(id: Long, hidden: Boolean) {
    database.runInTransaction {
        val old = category(id)
        // Without one left, a new entry could never be given a category.
        require(!hidden || dao.accounts().any { it.kind == old.kind && !it.hidden && it.id != id }) {
            "Keep at least one category showing."
        }
        dao.update(old.copy(hidden = hidden))
    }
}

/** What is recorded or planned with a category. */
fun Store.categoryUse(id: Long): CategoryUse = database.runInTransaction<CategoryUse> {
    CategoryUse(
        entries = dao.transactions().count { it.otherId == id || it.extraCategoryId == id },
        bills = dao.planned().count { it.categoryId == id },
        budget = dao.budgets().any { it.categoryId == id },
    )
}

/**
 * Deletes a category. Its entries and bills go [to] another one of its kind and from then on show only that
 * one, so this cannot be undone. Its budget is removed. With no entry or bill, [to] may be null.
 */
fun Store.deleteCategory(id: Long, to: MoveTo?) {
    database.runInTransaction {
        val old = category(id)
        val use = categoryUse(id)
        if (use.entries > 0 || use.bills > 0) {
            val target = when (val next = requireNotNull(to) { "Choose where its entries go." }) {
                MoveTo.Random -> randomCategory(old.kind)
                is MoveTo.Other -> category(next.categoryId)
            }
            require(target.id != id && target.kind == old.kind) { "Choose another category of the same kind." }
            dao.moveCategory(id, target.id)
            dao.moveExtraCategory(id, target.id)
            dao.movePlannedCategory(id, target.id)
            standIn(old, target)
        }
        require(dao.accounts().any { it.kind == old.kind && !it.hidden && it.id != id }) {
            "Keep at least one category showing."
        }
        dao.deleteBudgetsOf(id)
        dao.deleteAccount(id)
        // Everything has to load as before, or nothing is deleted.
        load()
    }
}

// The one made for records without another place, or the owner's own of that name. Made when first needed.
internal fun Store.randomCategory(kind: AccountKind): AccountRow {
    val rows = dao.accounts()
    rows.find { it.kind == kind && it.isStarter(RANDOM) }?.let { random ->
        val old = kind == AccountKind.EXPENSE && random.name == RANDOM && rows.none { it.kind.isCategory && it.isNamed(NONE) }
        val now = random.copy(hidden = false, name = if (old) NONE else random.name)
        if (now != random) dao.update(now)
        return now
    }
    val usual = if (kind == AccountKind.INCOME) RANDOM_INCOME else NONE
    val name = generateSequence(1) { it + 1 }
        .map { if (it == 1) usual else "$usual $it" }
        .first { name -> rows.none { it.kind.isCategory && it.isNamed(name) } }
    return category(addAccount(kind, name, starter = RANDOM).id)
}

// Where the app looked for the deleted one, such as Salary, it finds the one its records went to. Not for
// family: that would call everything else in there family support too.
private fun Store.standIn(old: AccountRow, target: AccountRow) {
    val roles = old.starter?.split('|').orEmpty().filter { it != FAMILY && it != RANDOM }
    if (roles.isEmpty()) return
    dao.update(target.copy(starter = ((target.starter ?: target.name).split('|') + roles).distinct().joinToString("|")))
}

/** Gives what the app adds by itself another name. An empty one brings the usual name back. */
fun Store.rename(own: OwnName, name: String) {
    database.runInTransaction {
        val wanted = name.trim().ifEmpty { null }
        if (wanted != null) {
            requireFreeCategoryName(wanted, except = null)
            require(settings().names.none { (other, said) -> other != own && said.equals(wanted, ignoreCase = true) }) {
                "Another category has that name."
            }
        }
        val row = row()
        dao.save(
            when (own) {
                OwnName.FEES -> row.copy(feesName = wanted)
                OwnName.INTEREST -> row.copy(interestName = wanted)
                OwnName.UNTRACKED -> row.copy(untrackedName = wanted)
            },
        )
    }
}

internal fun Store.category(id: Long): AccountRow {
    val row = requireNotNull(dao.accounts().find { it.id == id }) { "Choose a category." }
    requireCategoryKind(row.kind)
    return row
}

private fun Store.requireCategoryKind(kind: AccountKind) = require(kind.isCategory) { "That is not a category" }

// One name to a category, whether it is spending or income, or a filter could not tell them apart.
private fun Store.requireFreeCategoryName(name: String, except: Long?) {
    demand(name.isNotBlank(), Spot.NAME) { "Give the category a name." }
    val other = dao.accounts().find {
        it.kind.isCategory && it.id != except && it.isNamed(name)
    } ?: return
    demand(!other.hidden, Spot.NAME) { "A hidden category has that name. Show that one again, or use another name." }
    throw Refused(Spot.NAME, "Another category has that name.")
}

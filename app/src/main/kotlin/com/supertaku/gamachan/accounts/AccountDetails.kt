package com.supertaku.gamachan.accounts

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.changeAccount
import com.supertaku.gamachan.data.demandNotNull
import com.supertaku.gamachan.data.openAccount
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.setup.parseCentavos
import java.io.Serializable
import java.time.LocalDate

/** One account as typed on the Accounts tab. [id] is null for a new one. */
data class AccountDetails(
    val id: Long? = null,
    val kind: AccountKind = AccountKind.CASH,
    val name: String = "",
    /** Only asked for a new account. */
    val balance: String = "",
    val forSpending: Boolean = true,
    val dueDay: String = "",
) : Serializable {

    /** Saves this account and returns its id. Throws [IllegalArgumentException] with a message to show. */
    fun save(store: Store, today: LocalDate = LocalDate.now()): Long {
        val spending = forSpending && kind.isMoney
        val due = if (kind.isCard && dueDay.isNotBlank()) {
            demandNotNull(dueDay.trim().toIntOrNull()?.takeIf { it in 1..31 }, Spot.DUE_DAY) {
                "Type a due day from 1 to 31, or leave it empty."
            }
        } else {
            null
        }
        if (id == null) {
            val amount = demandNotNull(parseCentavos(balance), Spot.AMOUNT) { "Type the amount like 1,250.50." }
            return store.openAccount(kind, name, amount, spending, due, today).id
        }
        store.changeAccount(id, name, spending, due, kind)
        return id
    }
}

fun AccountRow.toDetails() = AccountDetails(
    id = id,
    kind = kind,
    name = name,
    forSpending = forSpending,
    dueDay = dueDay?.toString().orEmpty(),
)

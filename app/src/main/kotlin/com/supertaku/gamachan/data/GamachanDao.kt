package com.supertaku.gamachan.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface GamachanDao {
    @Query("SELECT * FROM accounts ORDER BY id")
    fun accounts(): List<AccountRow>

    @Insert
    fun insert(account: AccountRow): Long

    @Update
    fun update(account: AccountRow)

    @Query("DELETE FROM accounts WHERE id = :id")
    fun deleteAccount(id: Long)

    /** For a category about to be deleted. The entries stay as they are but for the category they show. */
    @Query("UPDATE transactions SET otherId = :to, budgetId = NULL WHERE otherId = :from")
    fun moveCategory(from: Long, to: Long)

    @Query("UPDATE transactions SET extraCategoryId = :to WHERE extraCategoryId = :from")
    fun moveExtraCategory(from: Long, to: Long)

    @Query("UPDATE planned SET categoryId = :to WHERE categoryId = :from")
    fun movePlannedCategory(from: Long, to: Long)

    @Query("SELECT * FROM transactions ORDER BY id")
    fun transactions(): List<TransactionRow>

    @Query("SELECT * FROM transactions WHERE id = :id")
    fun transaction(id: Long): TransactionRow?

    @Insert
    fun insert(transaction: TransactionRow)

    @Update
    fun update(transaction: TransactionRow)

    @Query("DELETE FROM transactions WHERE id = :id")
    fun deleteTransaction(id: Long)

    @Query("SELECT * FROM settings WHERE id = 1")
    fun settings(): SettingsRow?

    @Query("SELECT * FROM settings WHERE id = 1")
    fun settingsChanges(): Flow<SettingsRow?>

    @Upsert
    fun save(settings: SettingsRow)

    @Query("SELECT * FROM planned ORDER BY id")
    fun planned(): List<PlannedRow>

    @Query("SELECT * FROM planned WHERE id = :id")
    fun plannedItem(id: Long): PlannedRow?

    @Insert
    fun insert(planned: PlannedRow): Long

    @Update
    fun update(planned: PlannedRow)

    @Query("DELETE FROM planned WHERE id = :id")
    fun deletePlanned(id: Long)

    @Query("SELECT * FROM settled ORDER BY due, plannedId")
    fun settled(): List<SettledRow>

    @Query("SELECT * FROM settled WHERE plannedId = :plannedId AND due = :due")
    fun settledItem(plannedId: Long, due: Long): SettledRow?

    @Upsert
    fun save(settled: SettledRow)

    @Query("DELETE FROM settled WHERE transactionId = :transactionId")
    fun unsettle(transactionId: Long)

    /** Forgets the skips of an item from [start] on, and what was already paid. Payments with an entry stay. */
    @Query("DELETE FROM settled WHERE plannedId = :plannedId AND transactionId IS NULL AND due >= :start")
    fun deleteSkips(plannedId: Long, start: Long)

    @Query("SELECT * FROM paydays ORDER BY scheduled")
    fun paydays(): List<PaydayRow>

    @Query("SELECT * FROM paydays WHERE scheduled = :scheduled")
    fun payday(scheduled: Long): PaydayRow?

    @Upsert
    fun save(payday: PaydayRow)

    @Query("UPDATE paydays SET transactionId = NULL WHERE transactionId = :transactionId")
    fun unconfirm(transactionId: Long)

    @Query("DELETE FROM paydays WHERE scheduled = :scheduled")
    fun deletePayday(scheduled: Long)

    /** The ids of the transfers saved with the pay [transactionId]. */
    @Query("SELECT id FROM transactions WHERE paidWith = :transactionId ORDER BY id")
    fun savedWith(transactionId: Long): List<Long>

    @Query("SELECT * FROM bill_money ORDER BY id")
    fun billMoney(): List<BillMoneyRow>

    @Insert
    fun insert(money: BillMoneyRow): Long

    @Update
    fun update(money: BillMoneyRow)

    @Query("DELETE FROM bill_money WHERE id = :id")
    fun deleteBillMoney(id: Long)

    @Query("DELETE FROM bill_money WHERE plannedId = :plannedId")
    fun deleteMoneyOfBill(plannedId: Long)

    @Query("DELETE FROM bill_money WHERE transactionId = :transactionId")
    fun deleteBillMoneyOfEntry(transactionId: Long)

    @Query("DELETE FROM settled WHERE plannedId = :plannedId AND due = :due AND transactionId IS NULL")
    fun deleteSkip(plannedId: Long, due: Long)

    @Query("SELECT * FROM budgets ORDER BY id")
    fun budgets(): List<BudgetRow>

    @Insert
    fun insert(budget: BudgetRow): Long

    @Update
    fun update(budget: BudgetRow)

    @Query("DELETE FROM budgets WHERE id = :id")
    fun deleteBudget(id: Long)

    @Query("DELETE FROM budgets WHERE categoryId = :categoryId")
    fun deleteBudgetsOf(categoryId: Long)

    @Query("SELECT * FROM goals ORDER BY id")
    fun goals(): List<GoalRow>

    @Insert
    fun insert(goal: GoalRow): Long

    @Update
    fun update(goal: GoalRow)

    @Query("DELETE FROM goals WHERE id = :id")
    fun deleteGoal(id: Long)

    @Query("SELECT * FROM goal_moves ORDER BY id")
    fun goalMoves(): List<GoalMoveRow>

    @Insert
    fun insert(move: GoalMoveRow): Long

    @Update
    fun update(move: GoalMoveRow)

    @Query("DELETE FROM goal_moves WHERE id = :id")
    fun deleteGoalMove(id: Long)

    @Query("DELETE FROM goal_moves WHERE goalId = :goalId")
    fun deleteMovesOfGoal(goalId: Long)

    @Query("DELETE FROM goal_moves WHERE transactionId = :transactionId")
    fun deleteMovesOfEntry(transactionId: Long)

    @Query("SELECT * FROM goal_paydays ORDER BY goalId, scheduled")
    fun goalPaydays(): List<GoalPaydayRow>

    @Upsert
    fun save(payday: GoalPaydayRow)

    @Query("DELETE FROM goal_paydays WHERE goalId = :goalId")
    fun deletePaydaysOfGoal(goalId: Long)

    /** Forgets that these paydays were passed over. What was set aside stays. */
    @Query(
        "DELETE FROM goal_paydays WHERE goalId = :goalId AND scheduled IN (:scheduled) " +
            "AND moveId IS NULL AND transactionId IS NULL",
    )
    fun deleteGoalSkips(goalId: Long, scheduled: List<Long>)

    @Query("DELETE FROM goal_paydays WHERE moveId = :moveId")
    fun deletePaydaysOfMove(moveId: Long)

    @Query("DELETE FROM goal_paydays WHERE transactionId = :transactionId")
    fun deletePaydaysOfEntry(transactionId: Long)
}

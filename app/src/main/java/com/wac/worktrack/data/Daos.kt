package com.wac.worktrack.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface MoneyDao {
    @Query("SELECT * FROM settings WHERE id = 1")
    fun settings(): Flow<Settings?>

    @Upsert
    suspend fun saveSettings(settings: Settings)

    // Banks
    @Query("SELECT * FROM banks ORDER BY name")
    fun banks(): Flow<List<Bank>>

    @Upsert
    suspend fun saveBank(bank: Bank)

    @Delete
    suspend fun deleteBank(bank: Bank)

    @Query("UPDATE banks SET balancePaise = balancePaise + :deltaPaise WHERE id = :id")
    suspend fun adjustBank(id: Long, deltaPaise: Long)

    // Expenses
    @Query("SELECT * FROM expenses WHERE date BETWEEN :from AND :to ORDER BY date DESC, id DESC")
    fun expenses(from: Long, to: Long): Flow<List<Expense>>

    @Insert
    suspend fun insertExpense(expense: Expense)

    @Delete
    suspend fun deleteExpenseRow(expense: Expense)

    /** Spending leaves the bank it came from. */
    @Transaction
    suspend fun addExpense(expense: Expense) {
        insertExpense(expense)
        expense.bankId?.let { adjustBank(it, -expense.amountPaise) }
    }

    /** Deleting a spend puts the money back in its bank. */
    @Transaction
    suspend fun deleteExpense(expense: Expense) {
        deleteExpenseRow(expense)
        expense.bankId?.let { adjustBank(it, expense.amountPaise) }
    }

    // Money received
    @Query("SELECT * FROM incomes WHERE date BETWEEN :from AND :to ORDER BY date DESC, id DESC")
    fun incomes(from: Long, to: Long): Flow<List<Income>>

    @Insert
    suspend fun insertIncome(income: Income)

    @Delete
    suspend fun deleteIncomeRow(income: Income)

    /** Deleting received money takes it back out of its bank. */
    @Transaction
    suspend fun deleteIncome(income: Income) {
        deleteIncomeRow(income)
        income.bankId?.let { adjustBank(it, -income.amountPaise) }
    }

    // Bank SMS waiting to be checked
    @Query("SELECT * FROM pending_txns WHERE status = 0 ORDER BY date DESC, id DESC")
    fun pending(): Flow<List<PendingTxn>>

    /** Ignored when the SMS was already picked up. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPending(txn: PendingTxn)

    @Query("UPDATE pending_txns SET status = :status WHERE id = :id")
    suspend fun setPendingStatus(id: Long, status: Int)

    /** A checked money-sent SMS becomes a normal spend. */
    @Transaction
    suspend fun verifySpend(pendingId: Long, expense: Expense) {
        addExpense(expense)
        setPendingStatus(pendingId, PendingTxn.VERIFIED)
    }

    /** A checked money-received SMS goes into its bank. */
    @Transaction
    suspend fun verifyIncome(pendingId: Long, income: Income) {
        insertIncome(income)
        income.bankId?.let { adjustBank(it, income.amountPaise) }
        setPendingStatus(pendingId, PendingTxn.VERIFIED)
    }

    @Transaction
    suspend fun receiveSalary(settings: Settings, bankId: Long?, month: String) {
        bankId?.let { adjustBank(it, settings.salaryPaise) }
        saveSettings(settings.copy(lastSalaryMonth = month))
    }

    // Loans
    @Query("SELECT * FROM loans ORDER BY outstandingPaise DESC")
    fun loans(): Flow<List<Loan>>

    @Upsert
    suspend fun saveLoan(loan: Loan): Long

    @Query("UPDATE loans SET outstandingPaise = MAX(0, MIN(totalPaise, outstandingPaise + :deltaPaise)) WHERE id = :id")
    suspend fun adjustLoan(id: Long, deltaPaise: Long)

    @Delete
    suspend fun deleteLoanRow(loan: Loan)

    @Query("UPDATE payables SET loanId = NULL WHERE loanId = :loanId")
    suspend fun unlinkLoan(loanId: Long)

    /** The loan's EMI stays in monthly payables, just no longer tied to a loan. */
    @Transaction
    suspend fun deleteLoan(loan: Loan) {
        unlinkLoan(loan.id)
        deleteLoanRow(loan)
    }

    // People
    @Query("SELECT * FROM person_debts ORDER BY dueDate IS NULL, dueDate, person")
    fun personDebts(): Flow<List<PersonDebt>>

    @Upsert
    suspend fun savePersonDebt(debt: PersonDebt)

    @Delete
    suspend fun deletePersonDebt(debt: PersonDebt)

    // Monthly payables
    @Query("SELECT * FROM payables ORDER BY dueDay, title")
    fun payables(): Flow<List<Payable>>

    @Upsert
    suspend fun savePayable(payable: Payable)

    @Delete
    suspend fun deletePayable(payable: Payable)

    @Transaction
    suspend fun payPayable(payable: Payable, bankId: Long?, month: String) {
        bankId?.let { adjustBank(it, -payable.amountPaise) }
        payable.loanId?.let { adjustLoan(it, -payable.amountPaise) }
        savePayable(payable.copy(lastPaidMonth = month, lastPaidBankId = bankId))
    }

    /** Reverses [payPayable]: money back in the bank, back on the loan. */
    @Transaction
    suspend fun undoPayable(payable: Payable) {
        payable.lastPaidBankId?.let { adjustBank(it, payable.amountPaise) }
        payable.loanId?.let { adjustLoan(it, payable.amountPaise) }
        savePayable(payable.copy(lastPaidMonth = null, lastPaidBankId = null))
    }

    // Savings
    @Query("SELECT * FROM savings ORDER BY amountPaise DESC")
    fun savings(): Flow<List<Saving>>

    @Upsert
    suspend fun saveSaving(saving: Saving)

    @Delete
    suspend fun deleteSaving(saving: Saving)
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits ORDER BY timeMinutes IS NULL, timeMinutes, name")
    fun habits(): Flow<List<Habit>>

    @Query("SELECT * FROM habits")
    suspend fun habitsNow(): List<Habit>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun habit(id: Long): Habit?

    @Query("SELECT * FROM habit_logs")
    fun logs(): Flow<List<HabitLog>>

    @Query("SELECT EXISTS(SELECT 1 FROM habit_logs WHERE habitId = :habitId AND date = :date)")
    suspend fun isLogged(habitId: Long, date: Long): Boolean

    @Upsert
    suspend fun save(habit: Habit): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun log(log: HabitLog)

    @Delete
    suspend fun unlog(log: HabitLog)

    @Query("DELETE FROM habit_logs WHERE habitId = :habitId")
    suspend fun deleteLogs(habitId: Long)

    // Timers
    @Query("SELECT * FROM habit_timers WHERE date = :date")
    fun timers(date: Long): Flow<List<HabitTimer>>

    @Query("SELECT * FROM habit_timers WHERE habitId = :habitId AND date = :date")
    suspend fun timer(habitId: Long, date: Long): HabitTimer?

    @Query("SELECT * FROM habit_timers WHERE runningSince IS NOT NULL")
    suspend fun runningTimers(): List<HabitTimer>

    @Upsert
    suspend fun saveTimer(timer: HabitTimer)

    @Query("DELETE FROM habit_timers WHERE habitId = :habitId")
    suspend fun deleteTimers(habitId: Long)

    @Delete
    suspend fun deleteRow(habit: Habit)

    @Transaction
    suspend fun delete(habit: Habit) {
        deleteLogs(habit.id)
        deleteTimers(habit.id)
        deleteRow(habit)
    }
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals ORDER BY doneDay IS NOT NULL, endDate")
    fun goals(): Flow<List<Goal>>

    @Upsert
    suspend fun save(goal: Goal)

    @Delete
    suspend fun delete(goal: Goal)
}

@Dao
interface BlockDao {
    @Query("SELECT * FROM app_blocks ORDER BY id DESC")
    fun blocks(): Flow<List<AppBlock>>

    @Upsert
    suspend fun save(block: AppBlock)

    @Delete
    suspend fun delete(block: AppBlock)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY doneAt IS NOT NULL, atMillis")
    fun reminders(): Flow<List<Reminder>>

    /** Not done and due before [until] (overdue ones included), soonest first. */
    @Query("SELECT * FROM reminders WHERE doneAt IS NULL AND atMillis < :until ORDER BY atMillis")
    fun upcoming(until: Long): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun reminder(id: Long): Reminder?

    @Query("SELECT * FROM reminders WHERE doneAt IS NULL")
    suspend fun pendingNow(): List<Reminder>

    @Upsert
    suspend fun save(reminder: Reminder): Long

    @Delete
    suspend fun delete(reminder: Reminder)
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY date DESC, updatedAt DESC")
    fun notes(): Flow<List<Note>>

    @Upsert
    suspend fun save(note: Note)

    @Delete
    suspend fun delete(note: Note)
}

@Dao
interface LeaveDao {
    @Query("SELECT * FROM leaves ORDER BY fromDay")
    fun leaves(): Flow<List<Leave>>

    /** Leave that hasn't ended before [today]: going on now or coming up. */
    @Query("SELECT * FROM leaves WHERE toDay >= :today ORDER BY fromDay")
    fun current(today: Long): Flow<List<Leave>>

    @Query("SELECT * FROM leaves")
    suspend fun all(): List<Leave>

    @Upsert
    suspend fun save(leave: Leave): Long

    @Delete
    suspend fun delete(leave: Leave)
}

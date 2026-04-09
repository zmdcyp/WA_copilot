# Template Database Schema & Seed Data

## 1. Room Entity

```kotlin
@Entity(tableName = "templates")
data class TemplateEntity(
    @PrimaryKey val id: String,           // UUID
    val category: String,                  // category code
    val title: String,                     // agent-facing label
    @ColumnInfo(name = "body_en") val bodyEn: String,
    @ColumnInfo(name = "body_ur") val bodyUr: String,  // Roman Urdu
    val variables: String,                 // JSON: ["customer_name","amount"]
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)
```

## 2. Categories

| Code | Label | Description |
|---|---|---|
| `FIRST_REMIND` | First Reminder | Polite initial payment reminder |
| `FOLLOW_UP` | Follow-up | Second/third contact attempt |
| `OVERDUE_WARN` | Overdue Warning | Formal overdue notice |
| `PAY_CONFIRM` | Payment Confirmed | Acknowledge received payment |
| `PAY_PARTIAL` | Partial Payment | Acknowledge partial, request remainder |
| `ESCALATE` | Escalation | Warning of legal/collection action |
| `PTP` | Promise to Pay | Confirm PTP arrangement |
| `DISPUTE` | Dispute Response | Handle customer disputes |
| `GENERAL` | General | Greetings, closings, misc |

## 3. Variable Placeholders

| Variable | Source | Example |
|---|---|---|
| `{customer_name}` | Backend API / contact name | Ahmed Khan |
| `{amount}` | Backend API | ₨45,000 |
| `{due_date}` | Backend API | 15 March 2026 |
| `{days_overdue}` | Computed | 12 |
| `{agent_name}` | App config | Bilal |
| `{company_name}` | App config | Zanda Financials |
| `{reference_number}` | Backend API | ZF-2026-00451 |
| `{remaining_balance}` | Backend API | ₨22,500 |
| `{payment_date}` | Backend API | 3 April 2026 |
| `{partial_amount}` | Backend API | ₨22,500 |

### Variable Resolution

```kotlin
object VariableResolver {
    fun resolve(
        template: String,
        customerContext: CustomerContext?,
        agentConfig: AgentConfig
    ): String {
        var result = template
        val vars = mapOf(
            "{customer_name}" to (customerContext?.name ?: "Customer"),
            "{amount}" to (customerContext?.loanAmount?.formatRupees() ?: "[amount]"),
            "{due_date}" to (customerContext?.dueDate?.formatDate() ?: "[due_date]"),
            "{days_overdue}" to (customerContext?.daysOverdue?.toString() ?: "[days]"),
            "{agent_name}" to agentConfig.agentName,
            "{company_name}" to agentConfig.companyName,
            "{reference_number}" to (customerContext?.referenceNumber ?: "[ref]"),
            "{remaining_balance}" to (customerContext?.remainingBalance?.formatRupees() ?: "[balance]"),
            "{partial_amount}" to (customerContext?.lastPaymentAmount?.formatRupees() ?: "[partial]"),
            "{payment_date}" to (customerContext?.lastPaymentDate?.formatDate() ?: "[date]"),
        )
        vars.forEach { (key, value) -> result = result.replace(key, value) }
        return result
    }
}
```

## 4. DAO

```kotlin
@Dao
interface TemplateDao {
    @Query("SELECT * FROM templates WHERE is_active = 1 ORDER BY category, sort_order")
    fun getAllActive(): Flow<List<TemplateEntity>>

    @Query("SELECT * FROM templates WHERE category = :category AND is_active = 1 ORDER BY sort_order")
    fun getByCategory(category: String): Flow<List<TemplateEntity>>

    @Query("SELECT * FROM templates WHERE id = :id")
    suspend fun getById(id: String): TemplateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(template: TemplateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(templates: List<TemplateEntity>)

    @Query("UPDATE templates SET is_active = 0 WHERE id = :id")
    suspend fun softDelete(id: String)

    @Query("DELETE FROM templates WHERE id = :id")
    suspend fun hardDelete(id: String)

    @Query("SELECT DISTINCT category FROM templates WHERE is_active = 1 ORDER BY category")
    fun getActiveCategories(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM templates WHERE is_active = 1")
    fun getActiveCount(): Flow<Int>
}
```

## 5. Database Setup

```kotlin
@Database(entities = [TemplateEntity::class], version = 1, exportSchema = true)
abstract class TemplateDatabase : RoomDatabase() {
    abstract fun templateDao(): TemplateDao
}

// Hilt module
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): TemplateDatabase {
        return Room.databaseBuilder(context, TemplateDatabase::class.java, "copilot_templates.db")
            .createFromAsset("databases/seed_templates.db") // pre-populate
            .fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    fun provideTemplateDao(db: TemplateDatabase): TemplateDao = db.templateDao()
}
```

## 6. Seed Templates

Pre-populate with these templates. Agent can customize later.

### FIRST_REMIND

**EN**: "Dear {customer_name}, this is a friendly reminder from {company_name} regarding your payment of {amount} which was due on {due_date}. Please arrange payment at your earliest convenience. For any queries, feel free to respond to this message. Thank you. — {agent_name}"

**UR**: "Janab {customer_name}, ye {company_name} ki taraf se aik yaad dehani hai ke aap ki {amount} ki payment {due_date} ko wajib ul ada thi. Barae meherbani jald az jald payment ka intezam karein. Kisi bhi sawal ke liye is message ka jawab dein. Shukriya. — {agent_name}"

### FOLLOW_UP

**EN**: "Dear {customer_name}, we notice your payment of {amount} is now {days_overdue} days overdue (Ref: {reference_number}). Please arrange payment today to avoid further action. Reply here if you need to discuss a payment plan. — {agent_name}, {company_name}"

**UR**: "Janab {customer_name}, aap ki {amount} ki payment ab {days_overdue} din late hai (Ref: {reference_number}). Barae meherbani aaj hi payment ka intezam karein taa ke mazeed kaarwai se bacha ja sake. Payment plan ke liye yahan jawab dein. — {agent_name}, {company_name}"

### OVERDUE_WARN

**EN**: "Dear {customer_name}, IMPORTANT: Your payment of {amount} is now {days_overdue} days overdue. This is a formal notice that failure to pay within 48 hours may result in additional charges and escalation to our legal department. Please contact us immediately. Ref: {reference_number}. — {agent_name}, {company_name}"

**UR**: "Janab {customer_name}, AHEM: Aap ki {amount} ki payment ab {days_overdue} din late hai. Ye rasmi notice hai ke 48 ghanton mein payment na hone ki surat mein izafi charges aur qanooni kaarwai ho sakti hai. Fori rabta karein. Ref: {reference_number}. — {agent_name}, {company_name}"

### PAY_CONFIRM

**EN**: "Dear {customer_name}, we have received your payment of {amount} on {payment_date}. Thank you for your prompt payment. Your account is now up to date. Ref: {reference_number}. — {agent_name}, {company_name}"

**UR**: "Janab {customer_name}, aap ki {amount} ki payment {payment_date} ko moosool ho gayi. Aap ki baroqt payment ka shukriya. Aap ka account ab updated hai. Ref: {reference_number}. — {agent_name}, {company_name}"

### PAY_PARTIAL

**EN**: "Dear {customer_name}, we acknowledge your partial payment of {partial_amount} received on {payment_date}. Your remaining balance is {remaining_balance}. Please arrange to clear the balance at your earliest. Ref: {reference_number}. — {agent_name}, {company_name}"

**UR**: "Janab {customer_name}, aap ki {partial_amount} ki juzwi payment {payment_date} ko moosool hui. Baaqi raqam {remaining_balance} hai. Barae meherbani jald baaqi raqam ada karein. Ref: {reference_number}. — {agent_name}, {company_name}"

### ESCALATE

**EN**: "Dear {customer_name}, despite multiple reminders, your overdue amount of {amount} remains unpaid ({days_overdue} days). We regret to inform you that your case will be escalated to our legal department within 24 hours if payment is not received. Please contact us urgently. Ref: {reference_number}. — {agent_name}, {company_name}"

**UR**: "Janab {customer_name}, kai martaba yaad dehani ke baad bhi aap ki {amount} ki raqam ({days_overdue} din) baqi hai. Hum afsos se bata rahe hain ke 24 ghanton mein payment na milne par aap ka case qanooni department ko bheja jayega. Fori rabta karein. Ref: {reference_number}. — {agent_name}, {company_name}"

### PTP

**EN**: "Dear {customer_name}, thank you for confirming your commitment to pay {amount} by {due_date}. We have noted this arrangement (Ref: {reference_number}). Please ensure timely payment to avoid any further action. — {agent_name}, {company_name}"

**UR**: "Janab {customer_name}, {due_date} tak {amount} ada karne ke waade ka shukriya. Ye intezam note kar liya gaya hai (Ref: {reference_number}). Barae meherbani waqt par payment karein. — {agent_name}, {company_name}"

### DISPUTE

**EN**: "Dear {customer_name}, we have noted your concern regarding your account (Ref: {reference_number}). Our team is reviewing your case and will get back to you within 48 hours. In the meantime, please share any supporting documents. — {agent_name}, {company_name}"

**UR**: "Janab {customer_name}, aap ke account (Ref: {reference_number}) ke hawale se aap ki tashweesh note kar li gayi hai. Hamari team 48 ghanton mein jawab degi. Is doran koi bhi saboot/documents share karein. — {agent_name}, {company_name}"

### GENERAL — Greeting

**EN**: "Assalam o Alaikum {customer_name}, this is {agent_name} from {company_name}. How are you? I'm reaching out regarding your account."

**UR**: "Assalam o Alaikum {customer_name}, main {agent_name} {company_name} se baat kar raha hoon. Kaise hain aap? Main aap ke account ke hawale se rabta kar raha hoon."

### GENERAL — Closing

**EN**: "Thank you for your time, {customer_name}. If you have any questions, please don't hesitate to reach out. Have a good day. — {agent_name}"

**UR**: "Aap ke waqt ka shukriya, {customer_name}. Koi sawal ho to befikr hoke poochein. Acha din guzarein. — {agent_name}"

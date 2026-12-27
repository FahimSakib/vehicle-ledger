package com.fahim.vehicleledger.ui.i18n

import androidx.compose.runtime.Immutable
import com.fahim.vehicleledger.data.AppLanguage
import com.fahim.vehicleledger.domain.MonthLogic
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

@Immutable
data class AppStrings(
    val language: AppLanguage,
    val langToggleShort: String,
    val appTitle: String,
    val archiveTitle: String,
    val addVehicle: String,
    val editVehicle: String,
    val edit: String,
    val save: String,
    val cancel: String,
    val restore: String,
    val archive: String,
    val delete: String,
    val deletePermanently: String,
    val net: String,
    val allTimeNet: String,
    val totalCost: String,
    val totalIncome: String,
    val cost: String,
    val income: String,
    val date: String,
    val today: String,
    val expandAll: String,
    val collapseAll: String,
    val monthTotal: String,
    val nameLabel: String,
    val tokenLabel: String,
    val noteLabel: String,
    val openingCostLabel: String,
    val openingIncomeLabel: String,
    val openingSectionLabel: String,
    val openingLockedHint: String,
    val requiredError: String,
    val emptyVehiclesTitle: String,
    val emptyVehiclesBody: String,
    val emptyArchiveTitle: String,
    val emptyArchiveBody: String,
    val deleteDialogTitle: String,
    val deleteDialogBody: String,
    val archiveDialogTitle: String,
    val archiveDialogBody: String,
    val backContentDesc: String,
    val updateTitle: String,
    val currentVersionLabel: String,
    val checkForUpdate: String,
    val checkingUpdate: String,
    val upToDate: String,
    val updateAvailable: String,
    val updateNow: String,
    val downloadingUpdate: String,
    val installNow: String,
    val allowInstallTitle: String,
    val allowInstallBody: String,
    val openSettings: String,
    val updateFailed: String,
    val updateDataSafeNote: String,
    val retry: String,
    val close: String,
    val betaTag: String,
    val settingsTitle: String,
    val backupSectionTitle: String,
    val backupSectionBody: String,
    val exportBackup: String,
    val shareBackup: String,
    val importBackup: String,
    val backupSavedMsg: String,
    val backupRestoredMsg: String,
    val backupFailedMsg: String,
    val importDialogTitle: String,
    val importDialogSummary: String,
    val importMerge: String,
    val importReplace: String,
    val languageSectionTitle: String,
    val monthsFull: List<String>,
    val monthsShort: List<String>
) {
    private val enFormatter: NumberFormat = NumberFormat.getIntegerInstance(Locale.US)

    fun formatDigits(value: Long): String {
        val formatted = enFormatter.format(value)
        return if (language == AppLanguage.BN) MonthLogic.toBengaliDigits(formatted) else formatted
    }

    fun formatMoney(value: Long): String {
        return if (value < 0) {
            "-৳${formatDigits(-value)}"
        } else {
            "৳${formatDigits(value)}"
        }
    }

    fun formatRawDigits(raw: String): String {
        return if (language == AppLanguage.BN) MonthLogic.toBengaliDigits(raw) else raw
    }

    fun formatMonthYear(ym: YearMonth): String {
        val monthName = monthsFull[ym.monthValue - 1]
        val yearStr = if (language == AppLanguage.BN) {
            MonthLogic.toBengaliDigits(ym.year.toString())
        } else {
            ym.year.toString()
        }
        return "$monthName $yearStr"
    }

    fun formatDayShort(date: LocalDate): String {
        val dayStr = date.dayOfMonth.toString().padStart(2, '0')
        val displayDay = if (language == AppLanguage.BN) MonthLogic.toBengaliDigits(dayStr) else dayStr
        val monthShort = monthsShort[date.monthValue - 1]
        return "$displayDay $monthShort"
    }
}

private val EnglishStrings = AppStrings(
    language = AppLanguage.EN,
    langToggleShort = "বাংলা",
    appTitle = "Vehicle ledger",
    archiveTitle = "Archive",
    addVehicle = "Add vehicle",
    editVehicle = "Edit vehicle",
    edit = "Edit",
    save = "Save",
    cancel = "Cancel",
    restore = "Restore",
    archive = "Archive",
    delete = "Delete",
    deletePermanently = "Delete permanently",
    net = "Net",
    allTimeNet = "All-time net",
    totalCost = "Total cost",
    totalIncome = "Total income",
    cost = "Cost",
    income = "Income",
    date = "Date",
    today = "Today",
    expandAll = "Expand all",
    collapseAll = "Collapse all",
    monthTotal = "Month total",
    nameLabel = "Vehicle name",
    tokenLabel = "Number / token number",
    noteLabel = "Note or type (optional)",
    openingCostLabel = "Opening cost (৳)",
    openingIncomeLabel = "Opening income (৳)",
    openingSectionLabel = "Opening balance (optional)",
    openingLockedHint = "Disabled because daily entries already exist.",
    requiredError = "Required",
    emptyVehiclesTitle = "No vehicles yet",
    emptyVehiclesBody = "Add your first vehicle to start tracking daily cost and income.",
    emptyArchiveTitle = "Archive is empty",
    emptyArchiveBody = "Archived vehicles appear here. You can restore or delete them anytime.",
    deleteDialogTitle = "Delete vehicle?",
    deleteDialogBody = "This will permanently remove all daily records and opening balance for this vehicle. This cannot be undone.",
    archiveDialogTitle = "Archive vehicle?",
    archiveDialogBody = "This vehicle will move to Archive with all its data kept safe. You can restore it anytime.",
    backContentDesc = "Back",
    updateTitle = "App updates",
    currentVersionLabel = "Current version",
    checkForUpdate = "Check for update",
    checkingUpdate = "Checking GitHub releases…",
    upToDate = "You are on the latest version.",
    updateAvailable = "New version available",
    updateNow = "Update now",
    downloadingUpdate = "Downloading APK",
    installNow = "Install update",
    allowInstallTitle = "Allow install permission",
    allowInstallBody = "Enable \"Install unknown apps\" for Vehicle Ledger once so one-click updates can install.",
    openSettings = "Open settings",
    updateFailed = "Update check failed",
    updateDataSafeNote = "All local data stays preserved during updates.",
    retry = "Retry",
    close = "Close",
    betaTag = "Beta",
    settingsTitle = "Settings",
    backupSectionTitle = "Data backup",
    backupSectionBody = "Export a JSON backup to Downloads or share it to Google Drive. Import it anytime on any Android phone.",
    exportBackup = "Export file",
    shareBackup = "Share to Drive",
    importBackup = "Import backup",
    backupSavedMsg = "Backup saved successfully.",
    backupRestoredMsg = "Backup restored successfully.",
    backupFailedMsg = "Backup failed",
    importDialogTitle = "Restore backup?",
    importDialogSummary = "Found %1\$s vehicles and %2\$s daily entries.",
    importMerge = "Add alongside",
    importReplace = "Replace all",
    languageSectionTitle = "Language",
    monthsFull = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    ),
    monthsShort = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )
)

private val BengaliStrings = AppStrings(
    language = AppLanguage.BN,
    langToggleShort = "EN",
    appTitle = "যানবাহন হিসাব",
    archiveTitle = "আর্কাইভ",
    addVehicle = "নতুন গাড়ি",
    editVehicle = "গাড়ি এডিট",
    edit = "এডিট",
    save = "সংরক্ষণ",
    cancel = "বাতিল",
    restore = "ফিরিয়ে আনুন",
    archive = "আর্কাইভ",
    delete = "মুছে ফেলুন",
    deletePermanently = "স্থায়ীভাবে মুছুন",
    net = "নিট",
    allTimeNet = "মোট নিট",
    totalCost = "মোট খরচ",
    totalIncome = "মোট আয়",
    cost = "খরচ",
    income = "আয়",
    date = "তারিখ",
    today = "আজ",
    expandAll = "সব খুলুন",
    collapseAll = "সব বন্ধ করুন",
    monthTotal = "মাসের মোট",
    nameLabel = "গাড়ির নাম",
    tokenLabel = "নম্বর / টোকেন নম্বর",
    noteLabel = "নোট বা ধরন (অপশনাল)",
    openingCostLabel = "শুরুর খরচ (৳)",
    openingIncomeLabel = "শুরুর আয় (৳)",
    openingSectionLabel = "শুরুর হিসাব (অপশনাল)",
    openingLockedHint = "দৈনিক হিসাব থাকায় এটা বদলানো যাবে না।",
    requiredError = "দিতে হবে",
    emptyVehiclesTitle = "এখনও কোনো গাড়ি নেই",
    emptyVehiclesBody = "দৈনিক খরচ ও আয় হিসাব করতে প্রথম গাড়ি যোগ করুন।",
    emptyArchiveTitle = "আর্কাইভ খালি",
    emptyArchiveBody = "আর্কাইভ করা গাড়ি এখানে দেখা যাবে। চাইলে ফিরিয়ে আনতে বা মুছে ফেলতে পারবেন।",
    deleteDialogTitle = "গাড়ি মুছে ফেলবেন?",
    deleteDialogBody = "এই গাড়ির সব দৈনিক ও শুরুর হিসাব পুরোপুরি মুছে যাবে। এটা আর ফিরিয়ে আনা যাবে না।",
    archiveDialogTitle = "আর্কাইভ করবেন?",
    archiveDialogBody = "এই গাড়িটি সব ডাটা সহ আর্কাইভে যাবে। চাইলে যেকোনো সময় ফিরিয়ে আনতে পারবেন।",
    backContentDesc = "পিছনে",
    updateTitle = "অ্যাপ আপডেট",
    currentVersionLabel = "বর্তমান ভার্সন",
    checkForUpdate = "আপডেট খুঁজুন",
    checkingUpdate = "গিটহাব রিলিজ দেখা হচ্ছে…",
    upToDate = "আপনার অ্যাপ লেটেস্ট ভার্সনে আছে।",
    updateAvailable = "নতুন ভার্সন পাওয়া গেছে",
    updateNow = "এখনই আপডেট করুন",
    downloadingUpdate = "APK ডাউনলোড হচ্ছে",
    installNow = "ইনস্টল করুন",
    allowInstallTitle = "ইনস্টল অনুমতি দিন",
    allowInstallBody = "এক ক্লিকে আপডেট ইনস্টল করতে একবার \"Install unknown apps\" চালু করুন।",
    openSettings = "সেটিংস খুলুন",
    updateFailed = "আপডেট দেখা যায়নি",
    updateDataSafeNote = "আপডেট করলে আপনার সব ডাটা সেফ থাকবে।",
    retry = "আবার চেষ্টা",
    close = "বন্ধ করুন",
    betaTag = "বিটা",
    settingsTitle = "সেটিংস",
    backupSectionTitle = "ডাটা ব্যাকআপ",
    backupSectionBody = "JSON ব্যাকআপ ফাইল সেভ করুন বা সরাসরি গুগল ড্রাইভে শেয়ার করুন। যেকোনো Android ফোনে পরে ফিরিয়ে আনতে পারবেন।",
    exportBackup = "ফাইল সেভ",
    shareBackup = "ড্রাইভে শেয়ার",
    importBackup = "ব্যাকআপ আনুন",
    backupSavedMsg = "ব্যাকআপ সেভ হয়েছে।",
    backupRestoredMsg = "ব্যাকআপ থেকে ডাটা ফিরে এসেছে।",
    backupFailedMsg = "ব্যাকআপ হয়নি",
    importDialogTitle = "ব্যাকআপ ফিরিয়ে আনবেন?",
    importDialogSummary = "%1\$s টি গাড়ি এবং %2\$s টি দৈনিক হিসাব পাওয়া গেছে।",
    importMerge = "আগেরটার সাথে যোগ",
    importReplace = "সব বদলে দিন",
    languageSectionTitle = "ভাষা",
    monthsFull = listOf(
        "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
    ),
    monthsShort = listOf(
        "জানু", "ফেব্রু", "মার্চ", "এপ্রি", "মে", "জুন",
        "জুলাই", "আগ", "সেপ্টে", "অক্টো", "নভে", "ডিসে"
    )
)

fun stringsFor(language: AppLanguage): AppStrings =
    if (language == AppLanguage.BN) BengaliStrings else EnglishStrings

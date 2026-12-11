package com.smartmoney.app

import android.content.Context
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale
import androidx.compose.foundation.horizontalScroll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private val Navy = Color(0xFF07182D)
private val CardBlue = Color(0xFF102B48)
private val Cyan = Color(0xFF35C6E8)
private val Green = Color(0xFF42D69B)
private val Red = Color(0xFFFF667A)
private val White = Color(0xFFF2F7FC)
private val Muted = Color(0xFF91A8BD)
private const val PREFS = "smart_money_data"
private const val KEY = "operations"
private val currencies = listOf("UAH", "USD", "EUR")
private val defaultSources = listOf("Карта", "Наличные")
private val defaultExpenseCategories = listOf("Продукты", "Транспорт", "Дом", "Здоровье", "Покупки", "Развлечения", "Другое")
private val defaultIncomeCategories = listOf("Зарплата", "Подарки", "Дополнительный доход", "Инвестиции", "Другое")
private const val EXPENSE_CATEGORIES_KEY = "expense_categories"
private const val INCOME_CATEGORIES_KEY = "income_categories"
private const val SOURCES_KEY = "funding_sources"
private const val OPENING_BALANCES_KEY = "opening_balances"

private fun balanceKey(source: String, currency: String) = "$source|$currency"

private fun loadOpeningBalances(context: Context): MutableMap<String, Double> {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(OPENING_BALANCES_KEY, null) ?: return mutableMapOf()
    return try {
        val json = JSONObject(raw)
        json.keys().asSequence().associateWith { json.optDouble(it, 0.0) }.toMutableMap()
    } catch (_: Exception) { mutableMapOf() }
}

private fun saveOpeningBalances(context: Context, balances: Map<String, Double>) {
    val json = JSONObject()
    balances.forEach { (key, value) -> json.put(key, value) }
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(OPENING_BALANCES_KEY, json.toString()).apply()
}

private fun loadCategories(context: Context, key: String, defaults: List<String>): List<String> {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, null) ?: return defaults
    return try {
        val array = JSONArray(raw)
        (0 until array.length()).map { array.getString(it) }.filter { it.isNotBlank() }.distinct().ifEmpty { defaults }
    } catch (_: Exception) { defaults }
}

private fun loadSources(context: Context): List<String> = loadCategories(context, SOURCES_KEY, defaultSources)

private fun saveCategories(context: Context, key: String, categories: List<String>) {
    val array = JSONArray()
    categories.forEach { array.put(it) }
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(key, array.toString()).apply()
}

private fun periodStart(period: String): Long {
    val cal = Calendar.getInstance()
    when (period) {
        "День" -> Unit
        "Неделя" -> cal.add(Calendar.DAY_OF_YEAR, -6)
        "Месяц" -> cal.set(Calendar.DAY_OF_MONTH, 1)
        "Год" -> cal.set(Calendar.DAY_OF_YEAR, 1)
        else -> return 0L
    }
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

private fun dayStart(value: Long): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = value }
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

private data class MoneyOperation(
    val amount: Double,
    val isIncome: Boolean,
    val category: String,
    val note: String,
    val timestamp: Long,
    val currency: String = "UAH",
    val source: String = "Наличные",
    val isTransfer: Boolean = false
)

private fun loadOperations(context: Context): List<MoneyOperation> {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return emptyList()
    return try {
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                add(MoneyOperation(
                    item.getDouble("amount"), item.getBoolean("isIncome"),
                    item.optString("category", "Другое"), item.optString("note", ""),
                    item.optLong("timestamp"), item.optString("currency", "UAH").ifBlank { "UAH" },
                    item.optString("source", "Наличные").ifBlank { "Наличные" }, item.optBoolean("isTransfer", false)
                ))
            }
        }.sortedByDescending { it.timestamp }
    } catch (_: Exception) { emptyList() }
}

private fun saveOperations(context: Context, operations: List<MoneyOperation>) {
    val array = JSONArray()
    operations.forEach { op ->
        array.put(JSONObject().apply {
            put("amount", op.amount); put("isIncome", op.isIncome)
            put("category", op.category); put("note", op.note)
            put("timestamp", op.timestamp); put("currency", op.currency)
            put("source", op.source); put("isTransfer", op.isTransfer)
        })
    }
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, array.toString()).apply()
}

private fun money(value: Double, currency: String): String {
    val symbols = DecimalFormatSymbols(Locale.US).apply {
        groupingSeparator = ' '
        decimalSeparator = '.'
    }
    val formatter = DecimalFormat("#,##0.00", symbols).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
        isGroupingUsed = true
    }
    val symbol = when (currency) { "USD" -> "$"; "EUR" -> "€"; else -> "₴" }
    return "$symbol ${formatter.format(value)}"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SmartMoneyApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartMoneyApp() {
    val context = LocalContext.current
    val operations = remember { mutableStateListOf<MoneyOperation>() }
    var operationsLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val restored = withContext(Dispatchers.IO) { loadOperations(context) }
        operations.addAll(restored)
        operationsLoaded = true
    }
    var tab by remember { mutableStateOf("Главная") }
    var showAdd by remember { mutableStateOf(false) }
    var editingIndex by remember { mutableIntStateOf(-1) }
    val preferences = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val savedPeriod = preferences.getString("history_period", "Всё время") ?: "Всё время"
    var period by remember { mutableStateOf(savedPeriod.takeIf { it in listOf("День", "Неделя", "Месяц", "Год", "Интервал", "Всё время") } ?: "Всё время") }
    var rangeStart by remember { mutableLongStateOf(preferences.getLong("history_range_start", dayStart(System.currentTimeMillis()))) }
    var rangeEnd by remember { mutableLongStateOf(preferences.getLong("history_range_end", dayStart(System.currentTimeMillis()))) }
    var showRangePicker by remember { mutableStateOf(false) }
    var rangeStep by remember { mutableIntStateOf(0) }
    val expenseCategories = remember { mutableStateListOf<String>().apply { addAll(loadCategories(context, EXPENSE_CATEGORIES_KEY, defaultExpenseCategories)) } }
    val incomeCategories = remember { mutableStateListOf<String>().apply { addAll(loadCategories(context, INCOME_CATEGORIES_KEY, defaultIncomeCategories)) } }
    val fundingSources = remember { mutableStateListOf<String>().apply { addAll(loadSources(context)) } }
    var searchQuery by remember { mutableStateOf("") }
    var visibleOperationsCount by remember { mutableIntStateOf(100) }
    var showResetConfirmation by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val openingBalances = remember { mutableStateMapOf<String, Double>().apply { putAll(loadOpeningBalances(context)) } }

    MaterialTheme {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(drawerContainerColor = CardBlue) {
                    Column(Modifier.fillMaxHeight().width(320.dp).verticalScroll(rememberScrollState()).padding(18.dp)) {
                        Text("Балансы и счета", color = Cyan, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text("Начальные суммы и текущие остатки по каждому источнику.", color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(16.dp))
                        fundingSources.forEach { sourceName ->
                            Column(Modifier.fillMaxWidth().background(Navy, RoundedCornerShape(16.dp)).padding(12.dp)) {
                                Text(sourceName, color = White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                currencies.forEach { currency ->
                                    val key = balanceKey(sourceName, currency)
                                    val current = (openingBalances[key] ?: 0.0) + operations.filter { it.source == sourceName && it.currency == currency }.sumOf { if (it.isIncome) it.amount else -it.amount }
                                    Text("Текущий баланс: ${money(current, currency)}", color = Cyan, fontSize = 13.sp, modifier = Modifier.padding(top = 7.dp))
                                    OutlinedTextField(
                                        value = openingBalances[key]?.let { java.math.BigDecimal.valueOf(it).stripTrailingZeros().toPlainString() } ?: "",
                                        onValueChange = { raw ->
                                            val normalized = raw.filter { it.isDigit() || it == '.' }
                                            if (normalized.count { it == '.' } <= 1) {
                                                val value = normalized.toDoubleOrNull() ?: 0.0
                                                openingBalances[key] = value
                                                saveOpeningBalances(context, openingBalances)
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().padding(top = 5.dp),
                                        label = { Text("Начальный баланс • $currency") }, singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = White, unfocusedTextColor = White, focusedBorderColor = Cyan, unfocusedBorderColor = Muted, focusedLabelColor = Cyan, unfocusedLabelColor = Muted, cursorColor = Cyan)
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }
            }
        ) {
        Scaffold(
            containerColor = Navy,
            floatingActionButton = {
                FloatingActionButton(onClick = { showAdd = true }, containerColor = Cyan, contentColor = Navy) {
                    Text("+", fontSize = 30.sp)
                }
            },
            bottomBar = {
                NavigationBar(containerColor = CardBlue) {
                    listOf("Главная", "Операции", "Бюджет", "Настройки").forEach { item ->
                        NavigationBarItem(
                            selected = tab == item, onClick = { tab = item },
                            icon = {
                                val navIcon: ImageVector = when (item) {
                                    "Главная" -> Icons.Outlined.Home
                                    "Операции" -> Icons.Outlined.ReceiptLong
                                    "Бюджет" -> Icons.Outlined.AccountBalanceWallet
                                    else -> Icons.Outlined.Settings
                                }
                                Icon(navIcon, contentDescription = item, modifier = Modifier.size(27.dp))
                            },
                            label = { Text(item, fontSize = 12.sp, fontWeight = FontWeight.Medium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Cyan, selectedTextColor = Cyan, indicatorColor = Navy,
                                unselectedIconColor = Muted, unselectedTextColor = Muted
                            )
                        )
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("☰", color = Cyan, fontSize = 25.sp, modifier = Modifier.clickable { scope.launch { drawerState.open() } }.padding(end = 14.dp))
                    Text("SMART MONEY", color = Cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                }
                Spacer(Modifier.height(8.dp))
                Text(tab, color = White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(22.dp))
                when (tab) {
                    "Главная" -> {
                        Text("Балансы по валютам", color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        currencies.forEach { currency ->
                            val balance = operations.filter { it.currency == currency }.sumOf { if (it.isIncome) it.amount else -it.amount } +
                                fundingSources.sumOf { openingBalances[balanceKey(it, currency)] ?: 0.0 }
                            BalanceCard(balance, currency)
                            Spacer(Modifier.height(10.dp))
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("Балансы по источникам", color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        val sourceNames = (fundingSources.toList() + operations.map { it.source }).distinct()
                        sourceNames.forEach { sourceName ->
                            val sourceBalances = currencies.associateWith { currency ->
                                (openingBalances[balanceKey(sourceName, currency)] ?: 0.0) +
                                    operations.filter { it.source == sourceName && it.currency == currency }
                                        .sumOf { if (it.isIncome) it.amount else -it.amount }
                            }
                            SourceBalanceCard(sourceName, sourceBalances)
                            Spacer(Modifier.height(10.dp))
                        }
                        Spacer(Modifier.height(12.dp))
                        currencies.forEach { currency ->
                            val income = operations.filter { it.currency == currency && it.isIncome && !it.isTransfer }.sumOf { it.amount }
                            val expenses = operations.filter { it.currency == currency && !it.isIncome && !it.isTransfer }.sumOf { it.amount }
                            if (income > 0.0 || expenses > 0.0) {
                                Text(currency, color = Cyan, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    SummaryCard("Доходы", money(income, currency), Green, Modifier.weight(1f))
                                    SummaryCard("Расходы", money(expenses, currency), Red, Modifier.weight(1f))
                                }
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        SectionTitle("Последние операции")
                        Spacer(Modifier.height(12.dp))
                        if (operations.isEmpty()) EmptyState("Пока нет операций.\nНажмите +, чтобы добавить первую.")
                        else operations.take(5).forEach { op ->
                            OperationRow(op) { editingIndex = operations.indexOf(op) }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    "Операции" -> {
                        SectionTitle("История операций")
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = searchQuery, onValueChange = { searchQuery = it },
                            modifier = Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text("Поиск по описанию") },
                            trailingIcon = { if (searchQuery.isNotEmpty()) TextButton(onClick = { searchQuery = "" }) { Text("Очистить", color = Cyan) } },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = White, unfocusedTextColor = White,
                                focusedBorderColor = Cyan, unfocusedBorderColor = Muted,
                                focusedLabelColor = Cyan, unfocusedLabelColor = Muted, cursorColor = Cyan
                            )
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("День", "Неделя", "Месяц", "Год", "Интервал", "Всё время").forEach { item ->
                                FilterChip(
                                    selected = period == item,
                                    onClick = {
                                        if (item == "Интервал") {
                                            showRangePicker = true
                                            rangeStep = 0
                                        } else {
                                            period = item
                                            preferences.edit().putString("history_period", item).apply()
                                        }
                                    },
                                    label = { Text(item) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Cyan, selectedLabelColor = Navy, labelColor = White
                                    )
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        val filtered = operations.filter { op ->
                            when (period) {
                                "Интервал" -> op.timestamp >= dayStart(rangeStart) && op.timestamp < dayStart(rangeEnd) + 86400000L
                                "Всё время" -> true
                                else -> op.timestamp >= periodStart(period)
                            }
                        }.filter { op -> searchQuery.isBlank() || op.note.contains(searchQuery.trim(), ignoreCase = true) }
                            .sortedByDescending { it.timestamp }
                        LaunchedEffect(period, searchQuery) { visibleOperationsCount = 100 }
                        if (!operationsLoaded) {
                            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Cyan) }
                        } else if (filtered.isEmpty()) EmptyState(if (searchQuery.isNotBlank()) "По этому описанию ничего не найдено." else "За выбранный период операций нет.")
                        else {
                            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 600.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(filtered.take(visibleOperationsCount)) { op ->
                                    OperationRow(op) { editingIndex = operations.indexOf(op) }
                                }
                            }
                            if (filtered.size > visibleOperationsCount) {
                                OutlinedButton(onClick = { visibleOperationsCount += 100 }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Cyan)) {
                                    Text("Показать ещё (${filtered.size - visibleOperationsCount} осталось)")
                                }
                            }
                        }
                    }
                    "Бюджет" -> EmptyState("Бюджеты и финансовые цели добавим следующим этапом.")
                    "Настройки" -> {
                        MonefyImportPanel(
                            importedHashes = preferences.getString("monefy_import_hashes", "")?.split("|")?.filter { it.isNotBlank() } ?: emptyList(),
                            onImport = { preview ->
                                val sourceMap = preview.accounts.associate { it.id to it.name }
                                preview.accounts.forEach { account ->
                                    if (account.name !in fundingSources) fundingSources.add(account.name)
                                    if (account.currency in currencies) {
                                        val k = balanceKey(account.name, account.currency)
                                        openingBalances[k] = (openingBalances[k] ?: 0.0) + account.opening
                                    }
                                }
                                saveCategories(context, SOURCES_KEY, fundingSources)
                                saveOpeningBalances(context, openingBalances)
                                preview.categories.forEach { cat ->
                                    val target = if (cat.type.equals("Income", true)) incomeCategories else expenseCategories
                                    if (cat.name !in target) target.add(cat.name)
                                    saveCategories(context, if (cat.type.equals("Income", true)) INCOME_CATEGORIES_KEY else EXPENSE_CATEGORIES_KEY, target)
                                }
                                val importedOperations = mutableListOf<MoneyOperation>()
                                preview.transactions.forEach { tx ->
                                    val account = preview.accounts.firstOrNull { it.id == tx.accountId }
                                    val currency = account?.currency?.takeIf { it in currencies } ?: "UAH"
                                    val category = preview.categories.firstOrNull { it.id == tx.categoryId }?.name ?: "Другое"
                                    importedOperations.add(MoneyOperation(tx.amount, tx.income, category, tx.note, tx.time, currency, sourceMap[tx.accountId] ?: "Наличные"))
                                }
                                preview.transfers.forEach { tr ->
                                    val from = preview.accounts.firstOrNull { it.id == tr.from }
                                    val to = preview.accounts.firstOrNull { it.id == tr.to }
                                    val fromCurrency = from?.currency?.takeIf { it in currencies } ?: "UAH"
                                    val toCurrency = to?.currency?.takeIf { it in currencies } ?: fromCurrency
                                    importedOperations.add(MoneyOperation(tr.amount, false, "Перевод", tr.note, tr.time, fromCurrency, sourceMap[tr.from] ?: "Наличные", true))
                                    importedOperations.add(MoneyOperation(tr.amount, true, "Перевод", tr.note, tr.time, toCurrency, sourceMap[tr.to] ?: "Наличные", true))
                                }
                                val sorted = (operations.toList() + importedOperations).sortedByDescending { it.timestamp }
                                operations.clear(); operations.addAll(sorted)
                                saveOperations(context, operations)
                                val hashes = (preferences.getString("monefy_import_hashes", "")?.split("|") ?: emptyList()) + preview.fingerprint
                                preferences.edit().putString("monefy_import_hashes", hashes.distinct().joinToString("|")).apply()
                            }
                        )
                        Spacer(Modifier.height(18.dp))
                        HorizontalDivider(color = Muted.copy(alpha = 0.35f))
                        Spacer(Modifier.height(14.dp))
                        SectionTitle("Управление данными")
                        Text("Полностью удалит операции, счета, категории, источники финансирования, начальные балансы и историю импорта.", color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { showResetConfirmation = true }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Red), border = BorderStroke(1.dp, Red)) {
                            Text("Полный сброс данных")
                        }
                    }
                    else -> EmptyState("Раздел пока не настроен.")
                }
                Spacer(Modifier.height(90.dp))
            }
        }
        }
    }

    if (showAdd) AddOperationDialog(
        expenseCategories = expenseCategories,
        incomeCategories = incomeCategories,
        fundingSources = fundingSources,
        onRenameSource = { old, new ->
            operations.indices.forEach { i -> if (operations[i].source == old) operations[i] = operations[i].copy(source = new) }
            saveOperations(context, operations)
        },
        onRenameCategory = { old, new, income ->
            operations.indices.forEach { i ->
                val op = operations[i]
                if (op.isIncome == income && op.category == old) operations[i] = op.copy(category = new)
            }
            saveOperations(context, operations)
        },
        onDismiss = { showAdd = false },
        onSave = { operations.add(0, it); saveOperations(context, operations); showAdd = false }
    )

    if (showResetConfirmation) {
        AlertDialog(
            onDismissRequest = { showResetConfirmation = false }, containerColor = CardBlue,
            title = { Text("Полностью очистить Smart Money?", color = White) },
            text = { Text("Будут безвозвратно удалены все операции, счета, категории, источники финансирования, начальные балансы и сведения об импорте Monefy Pro. Приложение вернётся к исходному состоянию.", color = White) },
            confirmButton = { TextButton(onClick = {
                showResetConfirmation = false
                preferences.edit()
                    .remove(KEY)
                    .remove(EXPENSE_CATEGORIES_KEY)
                    .remove(INCOME_CATEGORIES_KEY)
                    .remove(SOURCES_KEY)
                    .remove(OPENING_BALANCES_KEY)
                    .remove("monefy_import_hashes")
                    .apply()
                operations.clear()
                expenseCategories.clear(); expenseCategories.addAll(defaultExpenseCategories)
                incomeCategories.clear(); incomeCategories.addAll(defaultIncomeCategories)
                fundingSources.clear(); fundingSources.addAll(defaultSources)
                openingBalances.clear()
                saveCategories(context, EXPENSE_CATEGORIES_KEY, defaultExpenseCategories)
                saveCategories(context, INCOME_CATEGORIES_KEY, defaultIncomeCategories)
                saveCategories(context, SOURCES_KEY, defaultSources)
                saveOpeningBalances(context, emptyMap())
                period = "Всё время"; searchQuery = ""; visibleOperationsCount = 100
                editingIndex = -1; tab = "Главная"
            }) { Text("Удалить всё", color = Red) } },
            dismissButton = { TextButton(onClick = { showResetConfirmation = false }) { Text("Отмена", color = Muted) } }
        )
    }

    if (showRangePicker) {
        key(rangeStep) {
            val pickerState = rememberDatePickerState(initialSelectedDateMillis = if (rangeStep == 0) rangeStart else rangeEnd)
            DatePickerDialog(
                onDismissRequest = {
                    showRangePicker = false
                    period = preferences.getString("history_period", "Всё время") ?: "Всё время"
                },
                confirmButton = {
                    TextButton(onClick = {
                        val chosen = pickerState.selectedDateMillis ?: System.currentTimeMillis()
                        if (rangeStep == 0) {
                            rangeStart = chosen
                            rangeStep = 1
                        } else {
                            if (chosen < rangeStart) {
                                val oldStart = rangeStart
                                rangeStart = chosen
                                rangeEnd = oldStart
                            } else rangeEnd = chosen
                            showRangePicker = false
                            period = "Интервал"
                            preferences.edit()
                                .putString("history_period", "Интервал")
                                .putLong("history_range_start", rangeStart)
                                .putLong("history_range_end", rangeEnd)
                                .apply()
                        }
                    }) { Text(if (rangeStep == 0) "Далее" else "Готово", color = Cyan) }
                },
                dismissButton = { TextButton(onClick = {
                    showRangePicker = false
                    period = preferences.getString("history_period", "Всё время") ?: "Всё время"
                }) { Text("Отмена", color = Muted) } }
            ) {
                Column(Modifier.background(CardBlue)) {
                    Text(if (rangeStep == 0) "Начало периода" else "Конец периода", color = White, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                    DatePicker(state = pickerState, title = null, headline = null, showModeToggle = false)
                }
            }
        }
    }

    if (editingIndex >= 0 && editingIndex < operations.size) {
        val current = operations[editingIndex]
        AddOperationDialog(
            initialOperation = current, title = "Редактировать операцию",
            expenseCategories = expenseCategories,
            incomeCategories = incomeCategories,
            fundingSources = fundingSources,
            onRenameSource = { old, new ->
                operations.indices.forEach { i -> if (operations[i].source == old) operations[i] = operations[i].copy(source = new) }
                saveOperations(context, operations)
            },
            onRenameCategory = { old, new, income ->
                operations.indices.forEach { i ->
                    val op = operations[i]
                    if (op.isIncome == income && op.category == old) operations[i] = op.copy(category = new)
                }
                saveOperations(context, operations)
            },
            onDismiss = { editingIndex = -1 },
            onDelete = {
                operations.removeAt(editingIndex)
                saveOperations(context, operations)
                editingIndex = -1
            },
            onSave = {
                operations[editingIndex] = it.copy(timestamp = current.timestamp)
                val sorted = operations.sortedByDescending { op -> op.timestamp }
                operations.clear(); operations.addAll(sorted)
                saveOperations(context, operations)
                editingIndex = -1
            }
        )
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, color = White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun EmptyState(message: String) {
    Box(Modifier.fillMaxWidth().background(CardBlue, RoundedCornerShape(18.dp)).padding(22.dp), contentAlignment = Alignment.Center) {
        Text(message, color = Muted, fontSize = 14.sp, lineHeight = 22.sp)
    }
}

@Composable
private fun BalanceCard(balance: Double, currency: String) {
    Column(Modifier.fillMaxWidth().background(CardBlue, RoundedCornerShape(20.dp)).padding(18.dp)) {
        Text("БАЛАНС • $currency", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Text(money(balance, currency), color = White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SourceBalanceCard(source: String, balances: Map<String, Double>) {
    Column(
        Modifier.fillMaxWidth().background(CardBlue, RoundedCornerShape(18.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Text(source, color = White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        currencies.forEach { currency ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(currency, color = Muted, fontSize = 13.sp)
                Text(
                    money(balances[currency] ?: 0.0, currency),
                    color = White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SummaryCard(title: String, amount: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.background(CardBlue, RoundedCornerShape(18.dp)).padding(16.dp)) {
        Text(title, color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        Text(amount, color = color, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun OperationRow(operation: MoneyOperation, onClick: () -> Unit) {
    val date = remember(operation.timestamp) { SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(operation.timestamp)) }
    Row(Modifier.fillMaxWidth().background(CardBlue, RoundedCornerShape(16.dp)).clickable { onClick() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(operation.category, color = White, fontWeight = FontWeight.SemiBold, maxLines = 2)
            if (operation.note.isNotBlank()) Text(operation.note, color = Muted, fontSize = 12.sp, maxLines = 2)
            Text("$date • ${operation.source}", color = Muted, fontSize = 11.sp, maxLines = 1)
        }
        val amountText = (if (operation.isIncome) "+" else "−") + money(operation.amount, operation.currency)
        Text(amountText,
            color = if (operation.isIncome) Green else Red, fontWeight = FontWeight.Bold,
            fontSize = when {
                amountText.length > 25 -> 9.sp
                amountText.length > 21 -> 10.sp
                amountText.length > 17 -> 12.sp
                amountText.length > 13 -> 14.sp
                else -> 16.sp
            },
            maxLines = 1, softWrap = false)
    }
}

@Composable
private fun CategoryManagerDialog(
    isIncome: Boolean,
    categories: List<String>,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var editingName by remember { mutableStateOf<String?>(null) }
    var editedName by remember { mutableStateOf("") }
    var deletingName by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBlue,
        title = { Text(if (isIncome) "Категории доходов" else "Категории расходов", color = White) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it },
                        label = { Text("Новая категория") }, singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = White, unfocusedTextColor = White,
                            focusedBorderColor = Cyan, unfocusedBorderColor = Muted,
                            focusedLabelColor = Cyan, unfocusedLabelColor = Muted
                        )
                    )
                    TextButton(enabled = newName.isNotBlank() && newName.trim() !in categories,
                        onClick = { onAdd(newName.trim()); newName = "" }) { Text("Добавить", color = Cyan) }
                }
                categories.forEach { name ->
                    Row(Modifier.fillMaxWidth().background(Navy, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(name, color = White, modifier = Modifier.weight(1f))
                        TextButton(onClick = { editingName = name; editedName = name }) { Text("Изм.", color = Cyan) }
                        TextButton(onClick = { deletingName = name }) { Text("×", color = Red) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово", color = Cyan) } }
    )

    editingName?.let { old ->
        AlertDialog(
            onDismissRequest = { editingName = null },
            containerColor = CardBlue,
            title = { Text("Переименовать категорию", color = White) },
            text = {
                OutlinedTextField(
                    value = editedName, onValueChange = { editedName = it },
                    label = { Text("Название") }, singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = White, unfocusedTextColor = White,
                        focusedBorderColor = Cyan, unfocusedBorderColor = Muted,
                        focusedLabelColor = Cyan, unfocusedLabelColor = Muted
                    )
                )
            },
            confirmButton = {
                TextButton(enabled = editedName.isNotBlank() && (editedName.trim() == old || editedName.trim() !in categories),
                    onClick = { if (editedName.trim() != old) onRename(old, editedName.trim()); editingName = null }) {
                    Text("Сохранить", color = Cyan)
                }
            },
            dismissButton = { TextButton(onClick = { editingName = null }) { Text("Отмена", color = Muted) } }
        )
    }

    deletingName?.let { name ->
        AlertDialog(
            onDismissRequest = { deletingName = null },
            containerColor = CardBlue,
            title = { Text("Удалить категорию?", color = White) },
            text = { Text("Старые операции останутся в истории.", color = White) },
            confirmButton = { TextButton(onClick = { onDelete(name); deletingName = null }) { Text("Удалить", color = Red) } },
            dismissButton = { TextButton(onClick = { deletingName = null }) { Text("Отмена", color = Muted) } }
        )
    }
}

@Composable
private fun SourceManagerDialog(
    sources: List<String>,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var editingName by remember { mutableStateOf<String?>(null) }
    var editedName by remember { mutableStateOf("") }
    var deletingName by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = CardBlue,
        title = { Text("Источники финансирования", color = White) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it }, label = { Text("Новый источник") },
                        singleLine = true, modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = White, unfocusedTextColor = White, focusedBorderColor = Cyan, unfocusedBorderColor = Muted, focusedLabelColor = Cyan, unfocusedLabelColor = Muted)
                    )
                    TextButton(enabled = newName.isNotBlank() && newName.trim() !in sources,
                        onClick = { onAdd(newName.trim()); newName = "" }) { Text("Добавить", color = Cyan) }
                }
                sources.forEach { name ->
                    Row(Modifier.fillMaxWidth().background(Navy, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, color = White, modifier = Modifier.weight(1f))
                        TextButton(onClick = { editingName = name; editedName = name }) { Text("Изм.", color = Cyan) }
                        TextButton(enabled = sources.size > 1, onClick = { deletingName = name }) { Text("×", color = Red) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово", color = Cyan) } }
    )
    editingName?.let { old ->
        AlertDialog(
            onDismissRequest = { editingName = null }, containerColor = CardBlue,
            title = { Text("Переименовать источник", color = White) },
            text = {
                OutlinedTextField(value = editedName, onValueChange = { editedName = it }, label = { Text("Название") }, singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = White, unfocusedTextColor = White, focusedBorderColor = Cyan, unfocusedBorderColor = Muted, focusedLabelColor = Cyan, unfocusedLabelColor = Muted))
            },
            confirmButton = { TextButton(enabled = editedName.isNotBlank() && (editedName.trim() == old || editedName.trim() !in sources),
                onClick = { if (editedName.trim() != old) onRename(old, editedName.trim()); editingName = null }) { Text("Сохранить", color = Cyan) } },
            dismissButton = { TextButton(onClick = { editingName = null }) { Text("Отмена", color = Muted) } }
        )
    }
    deletingName?.let { name ->
        AlertDialog(
            onDismissRequest = { deletingName = null }, containerColor = CardBlue,
            title = { Text("Удалить источник?", color = White) },
            text = { Text("Старые операции останутся в истории с прежним названием источника.") },
            confirmButton = { TextButton(onClick = { onDelete(name); deletingName = null }) { Text("Удалить", color = Red) } },
            dismissButton = { TextButton(onClick = { deletingName = null }) { Text("Отмена", color = Muted) } }
        )
    }
}

@Composable
private fun AddOperationDialog(
    onDismiss: () -> Unit,
    onSave: (MoneyOperation) -> Unit,
    expenseCategories: MutableList<String>,
    incomeCategories: MutableList<String>,
    fundingSources: MutableList<String>,
    onRenameSource: (String, String) -> Unit,
    onRenameCategory: (String, String, Boolean) -> Unit,
    initialOperation: MoneyOperation? = null,
    title: String = "Новая операция",
    onDelete: (() -> Unit)? = null
) {
    var isIncome by remember(initialOperation) { mutableStateOf(initialOperation?.isIncome ?: false) }
    var amount by remember(initialOperation) { mutableStateOf(initialOperation?.amount?.let { java.math.BigDecimal.valueOf(it).stripTrailingZeros().toPlainString() } ?: "") }
    var note by remember(initialOperation) { mutableStateOf(initialOperation?.note ?: "") }
    var category by remember(initialOperation) { mutableStateOf(initialOperation?.category ?: "Продукты") }
    var currency by remember(initialOperation) { mutableStateOf(initialOperation?.currency ?: "UAH") }
    var source by remember(initialOperation) { mutableStateOf(initialOperation?.source ?: "Наличные") }
    var menuOpen by remember { mutableStateOf(false) }
    var currencyOpen by remember { mutableStateOf(false) }
    var sourceOpen by remember { mutableStateOf(false) }
    var manageCategoriesOpen by remember { mutableStateOf(false) }
    var manageSourcesOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val categories = if (isIncome) incomeCategories else expenseCategories
    val parsed = amount.toDoubleOrNull()
    val valid = parsed != null && parsed > 0.0
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = White, unfocusedTextColor = White,
        focusedBorderColor = Cyan, unfocusedBorderColor = Muted,
        focusedLabelColor = Cyan, unfocusedLabelColor = Muted, cursorColor = Cyan
    )

    AlertDialog(
        onDismissRequest = onDismiss, containerColor = CardBlue,
        title = { Text(title, color = White, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !isIncome, onClick = {
                        isIncome = false
                        if (category !in listOf("Продукты", "Транспорт", "Дом", "Здоровье", "Покупки", "Развлечения", "Другое")) category = "Продукты"
                    }, label = { Text("Расход") })
                    FilterChip(selected = isIncome, onClick = {
                        isIncome = true
                        if (category !in listOf("Зарплата", "Подарки", "Дополнительный доход", "Инвестиции", "Другое")) category = "Зарплата"
                    }, label = { Text("Доход") })
                }
                Box(Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = amount, onValueChange = { input ->
                            val normalized = input.filter { it.isDigit() || it == '.' }
                            amount = if (normalized.count { it == '.' } <= 1) normalized else amount
                        }, label = { Text("Сумма") },
                        suffix = {
                            Box {
                                Text(
                                    when (currency) { "USD" -> "$ ▾"; "EUR" -> "€ ▾"; else -> "₴ ▾" },
                                    color = Cyan, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { currencyOpen = true }.padding(horizontal = 4.dp, vertical = 6.dp)
                                )
                                DropdownMenu(
                                    expanded = currencyOpen,
                                    onDismissRequest = { currencyOpen = false },
                                    modifier = Modifier.background(CardBlue)
                                ) {
                                    currencies.forEach { item ->
                                        DropdownMenuItem(
                                            text = { Text(when (item) { "USD" -> "$  USD"; "EUR" -> "€  EUR"; else -> "₴  UAH" }, color = White) },
                                            onClick = { currency = item; currencyOpen = false }
                                        )
                                    }
                                }
                            }
                        },
                        singleLine = true, colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Box(Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = source,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Источник финансирования") },
                        trailingIcon = { Text("▾", color = Cyan, modifier = Modifier.clickable { sourceOpen = true }) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = White, unfocusedTextColor = White,
                            focusedBorderColor = if (sourceOpen) Cyan else Muted,
                            unfocusedBorderColor = if (sourceOpen) Cyan else Muted,
                            focusedLabelColor = if (sourceOpen) Cyan else Muted,
                            unfocusedLabelColor = Muted
                        ),
                        modifier = Modifier.fillMaxWidth().clickable { sourceOpen = true }
                    )
                    DropdownMenu(
                        expanded = sourceOpen,
                        onDismissRequest = { sourceOpen = false },
                        modifier = Modifier.background(CardBlue)
                    ) {
                        fundingSources.forEach { item ->
                            DropdownMenuItem(text = { Text(item, color = White) }, onClick = { source = item; sourceOpen = false })
                        }
                        HorizontalDivider(color = Muted.copy(alpha = 0.4f))
                        DropdownMenuItem(text = { Text("＋ Управление источниками", color = Cyan) }, onClick = { sourceOpen = false; manageSourcesOpen = true })
                    }
                }
                Box {
                    OutlinedTextField(
                        value = category, onValueChange = {}, readOnly = true, label = { Text("Категория") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = White, unfocusedTextColor = White,
                            focusedBorderColor = if (menuOpen) Cyan else Muted,
                            unfocusedBorderColor = if (menuOpen) Cyan else Muted,
                            focusedLabelColor = if (menuOpen) Cyan else Muted,
                            unfocusedLabelColor = Muted, cursorColor = Cyan
                        ),
                        trailingIcon = { Text("▾", color = Cyan, modifier = Modifier.clickable { menuOpen = true }) },
                        modifier = Modifier.fillMaxWidth().clickable { menuOpen = true }
                    )
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, modifier = Modifier.background(CardBlue)) {
                        categories.forEach { item -> DropdownMenuItem(text = { Text(item, color = White) }, onClick = { category = item; menuOpen = false }) }
                        HorizontalDivider(color = Muted.copy(alpha = 0.4f))
                        DropdownMenuItem(
                            text = { Text("＋ Управление категориями", color = Cyan) },
                            onClick = { menuOpen = false; manageCategoriesOpen = true }
                        )
                    }
                }
                OutlinedTextField(
                    value = note, onValueChange = { note = it }, label = { Text("Описание (необязательно)") },
                    singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                onSave(MoneyOperation(parsed!!, isIncome, category, note.trim(),
                    initialOperation?.timestamp ?: System.currentTimeMillis(), currency, source))
            }) { Text("Сохранить", color = Cyan) }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null && initialOperation != null) {
                    TextButton(onClick = { confirmDelete = true }) { Text("Удалить", color = Red) }
                }
                TextButton(onClick = onDismiss) { Text("Отмена", color = Muted) }
            }
        }
    )

    if (confirmDelete && initialOperation != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = CardBlue,
            title = { Text("Удалить операцию?", color = White) },
            text = {
                val action = if (initialOperation.isIncome) "будет списана с баланса" else "будет возвращена на баланс"
                Text(
                    "${money(initialOperation.amount, initialOperation.currency)} $action (${initialOperation.source}).\n\nОперация будет удалена из истории.",
                    color = White
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Удалить", color = Red) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена", color = Muted) } }
        )
    }

    if (manageSourcesOpen) {
        SourceManagerDialog(
            sources = fundingSources,
            onDismiss = { manageSourcesOpen = false },
            onAdd = { name -> if (name !in fundingSources) { fundingSources.add(name); saveCategories(context, SOURCES_KEY, fundingSources) } },
            onRename = { old, new ->
                val index = fundingSources.indexOf(old)
                if (index >= 0 && new !in fundingSources) {
                    fundingSources[index] = new
                    saveCategories(context, SOURCES_KEY, fundingSources)
                    onRenameSource(old, new)
                    if (source == old) source = new
                }
            },
            onDelete = { name ->
                fundingSources.remove(name)
                saveCategories(context, SOURCES_KEY, fundingSources)
                if (source == name) source = fundingSources.firstOrNull() ?: "Наличные"
            }
        )
    }

    if (manageCategoriesOpen) {
        CategoryManagerDialog(
            isIncome = isIncome,
            categories = categories,
            onDismiss = { manageCategoriesOpen = false },
            onAdd = { name ->
                if (name !in categories) {
                    val target = if (isIncome) incomeCategories else expenseCategories
                    target.add(name)
                    saveCategories(context, if (isIncome) INCOME_CATEGORIES_KEY else EXPENSE_CATEGORIES_KEY, target)
                }
            },
            onRename = { old, new ->
                val target = if (isIncome) incomeCategories else expenseCategories
                val index = target.indexOf(old)
                if (index >= 0 && new !in target) {
                    target[index] = new
                    saveCategories(context, if (isIncome) INCOME_CATEGORIES_KEY else EXPENSE_CATEGORIES_KEY, target)
                    onRenameCategory(old, new, isIncome)
                    if (category == old) category = new
                }
            },
            onDelete = { name ->
                val target = if (isIncome) incomeCategories else expenseCategories
                target.remove(name)
                saveCategories(context, if (isIncome) INCOME_CATEGORIES_KEY else EXPENSE_CATEGORIES_KEY, target)
            }
        )
    }
}

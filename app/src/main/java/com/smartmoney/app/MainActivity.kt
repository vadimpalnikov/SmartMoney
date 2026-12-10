
package com.smartmoney.app

import android.content.Context
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Navy = Color(0xFF07182D)
private val CardBlue = Color(0xFF102B48)
private val Cyan = Color(0xFF35C6E8)
private val Green = Color(0xFF42D69B)
private val Red = Color(0xFFFF667A)
private val White = Color(0xFFF2F7FC)
private val Muted = Color(0xFF91A8BD)

private const val PREFS = "smart_money_data"
private const val KEY = "operations"

private data class MoneyOperation(
    val amount: Double,
    val isIncome: Boolean,
    val category: String,
    val note: String,
    val timestamp: Long
)

private fun loadOperations(context: Context): List<MoneyOperation> {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(KEY, null) ?: return emptyList()

    return try {
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                add(
                    MoneyOperation(
                        item.getDouble("amount"),
                        item.getBoolean("isIncome"),
                        item.optString("category", "Другое"),
                        item.optString("note", ""),
                        item.optLong("timestamp")
                    )
                )
            }
        }.sortedByDescending { it.timestamp }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun saveOperations(
    context: Context,
    operations: List<MoneyOperation>
) {
    val array = JSONArray()

    operations.forEach {
        array.put(JSONObject().apply {
            put("amount", it.amount)
            put("isIncome", it.isIncome)
            put("category", it.category)
            put("note", it.note)
            put("timestamp", it.timestamp)
        })
    }

    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit().putString(KEY, array.toString()).apply()
}

private fun money(value: Double): String {
    val formatter = NumberFormat.getNumberInstance(Locale("ru")).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    return "${formatter.format(value)} ₴"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SmartMoneyApp() }
    }
}

@Composable
fun SmartMoneyApp() {
    val context = LocalContext.current

    val operations = remember {
        mutableStateListOf<MoneyOperation>().apply {
            addAll(loadOperations(context))
        }
    }

    var tab by remember { mutableStateOf("Главная") }
    var showAdd by remember { mutableStateOf(false) }

    val income = operations.filter { it.isIncome }.sumOf { it.amount }
    val expenses = operations.filterNot { it.isIncome }.sumOf { it.amount }

    MaterialTheme {
        Scaffold(
            containerColor = Navy,
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { showAdd = true },
                    containerColor = Cyan,
                    contentColor = Navy
                ) {
                    Text("+", fontSize = 30.sp)
                }
            },
            bottomBar = {
                NavigationBar(containerColor = CardBlue) {
                    listOf("Главная", "Операции", "Бюджет", "Настройки").forEach {
                        NavigationBarItem(
                            selected = tab == it,
                            onClick = { tab = it },
                            icon = {
                                Text(
                                    when (it) {
                                        "Главная" -> "⌂"
                                        "Операции" -> "↕"
                                        "Бюджет" -> "◷"
                                        else -> "⚙"
                                    },
                                    fontSize = 20.sp
                                )
                            },
                            label = { Text(it, fontSize = 10.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Cyan,
                                selectedTextColor = Cyan,
                                indicatorColor = Navy,
                                unselectedIconColor = Muted,
                                unselectedTextColor = Muted
                            )
                        )
                    }
                }
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
                Spacer(Modifier.height(20.dp))

                Text(
                    "SMART MONEY",
                    color = Cyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    tab,
                    color = White,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(22.dp))

                when (tab) {
                    "Главная" -> {
                        BalanceCard(income - expenses)

                        Spacer(Modifier.height(18.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SummaryCard(
                                "Доходы",
                                money(income),
                                Green,
                                Modifier.weight(1f)
                            )
                            SummaryCard(
                                "Расходы",
                                money(expenses),
                                Red,
                                Modifier.weight(1f)
                            )
                        }

                        Spacer(Modifier.height(24.dp))
                        SectionTitle("Последние операции")
                        Spacer(Modifier.height(12.dp))

                        if (operations.isEmpty()) {
                            EmptyState(
                                "Пока нет операций.\nНажмите +, чтобы добавить первую."
                            )
                        } else {
                            operations.take(5).forEach {
                                OperationRow(it)
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }

                    "Операции" -> {
                        SectionTitle("История операций")
                        Spacer(Modifier.height(12.dp))

                        if (operations.isEmpty()) {
                            EmptyState(
                                "История пока пуста.\nНажмите +, чтобы добавить операцию."
                            )
                        } else {
                            operations.forEach {
                                OperationRow(it)
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }

                    "Бюджет" -> EmptyState(
                        "Бюджеты и финансовые цели добавим следующим этапом."
                    )

                    else -> EmptyState(
                        "Настройки приложения добавим следующим этапом."
                    )
                }

                Spacer(Modifier.height(90.dp))
            }
        }
    }

    if (showAdd) {
        AddOperationDialog(
            onDismiss = { showAdd = false },
            onSave = {
                operations.add(0, it)
                saveOperations(context, operations)
                showAdd = false
            }
        )
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        title,
        color = White,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun EmptyState(message: String) {
    Box(
        Modifier.fillMaxWidth()
            .background(CardBlue, RoundedCornerShape(18.dp))
            .padding(22.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            message,
            color = Muted,
            fontSize = 14.sp,
            lineHeight = 22.sp
        )
    }
}

@Composable
private fun BalanceCard(balance: Double) {
    Column(
        Modifier.fillMaxWidth()
            .background(CardBlue, RoundedCornerShape(24.dp))
            .padding(22.dp)
    ) {
        Text("ОБЩИЙ БАЛАНС", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))

        Text(
            money(balance),
            color = White,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(14.dp))
        Text("Все счета", color = Cyan, fontSize = 13.sp)
    }
}

@Composable
private fun SummaryCard(
    title: String,
    amount: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.background(CardBlue, RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Text(title, color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))

        Text(
            amount,
            color = color,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun OperationRow(operation: MoneyOperation) {
    val date = remember(operation.timestamp) {
        SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
            .format(Date(operation.timestamp))
    }

    Row(
        Modifier.fillMaxWidth()
            .background(CardBlue, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                operation.category,
                color = White,
                fontWeight = FontWeight.SemiBold
            )

            if (operation.note.isNotBlank()) {
                Text(operation.note, color = Muted, fontSize = 12.sp)
            }

            Text(date, color = Muted, fontSize = 11.sp)
        }

        Text(
            (if (operation.isIncome) "+" else "−") + money(operation.amount),
            color = if (operation.isIncome) Green else Red,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun AddOperationDialog(
    onDismiss: () -> Unit,
    onSave: (MoneyOperation) -> Unit
) {
    var isIncome by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Продукты") }
    var menuOpen by remember { mutableStateOf(false) }

    val categories = if (isIncome) {
        listOf(
            "Зарплата",
            "Подарки",
            "Дополнительный доход",
            "Инвестиции",
            "Другое"
        )
    } else {
        listOf(
            "Продукты",
            "Транспорт",
            "Дом",
            "Здоровье",
            "Покупки",
            "Развлечения",
            "Другое"
        )
    }

    val parsed = amount.replace(',', '.').toDoubleOrNull()
    val valid = parsed != null && parsed > 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBlue,
        title = {
            Text(
                "Новая операция",
                color = White,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isIncome,
                        onClick = {
                            isIncome = false
                            category = "Продукты"
                        },
                        label = { Text("Расход") }
                    )

                    FilterChip(
                        selected = isIncome,
                        onClick = {
                            isIncome = true
                            category = "Зарплата"
                        },
                        label = { Text("Доход") }
                    )
                }

                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Сумма") },
                    suffix = { Text("₴") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal
                    )
                )

                Box {
                    OutlinedTextField(
                        value = category,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Категория") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = White,
                            unfocusedTextColor = White,
                            focusedBorderColor = Cyan,
                            unfocusedBorderColor = Muted,
                            focusedLabelColor = Cyan,
                            unfocusedLabelColor = Muted,
                            cursorColor = Cyan
                        ),
                        trailingIcon = {
                            Text(
                                "▾",
                                color = Cyan,
                                modifier = Modifier.clickable {
                                    menuOpen = true
                                }
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { menuOpen = true }
                    )

                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        modifier = Modifier.background(CardBlue)
                    ) {
                        categories.forEach {
                            DropdownMenuItem(
                                text = {
                                    Text(it, color = White)
                                },
                                onClick = {
                                    category = it
                                    menuOpen = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Описание (необязательно)") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onSave(
                        MoneyOperation(
                            parsed!!,
                            isIncome,
                            category,
                            note.trim(),
                            System.currentTimeMillis()
                        )
                    )
                }
            ) {
                Text("Сохранить", color = Cyan)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = Muted)
            }
        }
    )
}

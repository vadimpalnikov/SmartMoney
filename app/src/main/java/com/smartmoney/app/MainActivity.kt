package com.smartmoney.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Navy = Color(0xFF07182D)
private val CardBlue = Color(0xFF102B48)
private val Cyan = Color(0xFF35C6E8)
private val Green = Color(0xFF42D69B)
private val Red = Color(0xFFFF667A)
private val White = Color(0xFFF2F7FC)
private val Muted = Color(0xFF91A8BD)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SmartMoneyApp()
        }
    }
}

@Composable
fun SmartMoneyApp() {
    var selectedTab by remember { mutableStateOf("Главная") }
    var showAdd by remember { mutableStateOf(false) }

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
                    listOf("Главная", "Операции", "Бюджет", "Настройки").forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            icon = {
                                Text(
                                    when (tab) {
                                        "Главная" -> "⌂"
                                        "Операции" -> "↕"
                                        "Бюджет" -> "◷"
                                        else -> "⚙"
                                    },
                                    fontSize = 20.sp
                                )
                            },
                            label = { Text(tab, fontSize = 10.sp) },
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
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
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
                    selectedTab,
                    color = White,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(22.dp))

                if (selectedTab == "Главная") {
                    BalanceCard()
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SummaryCard("Доходы", "0,00 ₴", Green, Modifier.weight(1f))
                        SummaryCard("Расходы", "0,00 ₴", Red, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(
                        "Последние операции",
                        color = White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CardBlue, RoundedCornerShape(18.dp))
                            .padding(22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Пока нет операций.\nНажмите +, чтобы добавить первую.",
                            color = Muted,
                            fontSize = 14.sp,
                            lineHeight = 22.sp
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CardBlue, RoundedCornerShape(18.dp))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            when (selectedTab) {
                                "Операции" -> "Здесь будет история доходов и расходов."
                                "Бюджет" -> "Здесь будут бюджеты и финансовые цели."
                                else -> "Здесь будут настройки приложения."
                            },
                            color = Muted,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            containerColor = CardBlue,
            title = { Text("Новая операция", color = White) },
            text = {
                Text(
                    "Добавление доходов и расходов будет подключено на следующем этапе.",
                    color = Muted
                )
            },
            confirmButton = {
                TextButton(onClick = { showAdd = false }) {
                    Text("Понятно", color = Cyan)
                }
            }
        )
    }
}

@Composable
fun BalanceCard() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                CardBlue,
                RoundedCornerShape(24.dp)
            )
            .padding(22.dp)
    ) {
        Text("ОБЩИЙ БАЛАНС", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))
        Text(
            "0,00 ₴",
            color = White,
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(14.dp))
        Text("Все счета", color = Cyan, fontSize = 13.sp)
    }
}

@Composable
fun SummaryCard(
    title: String,
    amount: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(CardBlue, RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Text(title, color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        Text(
            amount,
            color = color,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

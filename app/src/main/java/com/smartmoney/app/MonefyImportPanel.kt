package com.smartmoney.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun MonefyImportPanel(
    importedHashes: List<String>,
    onImport: (MonefyBinImport.Preview) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<MonefyBinImport.Preview?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            loading = true
            error = null
            scope.launch {
                try { preview = withContext(Dispatchers.IO) { MonefyBinImport.inspect(context, uri) } }
                catch (e: Exception) { error = e.message ?: "Не удалось прочитать файл." }
                finally { loading = false }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Восстановление из Monefy Pro", color = Color(0xFFF2F7FC), fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        Text("Выбери резервную копию BIN. Оригинал останется без изменений.", color = Color(0xFF91A8BD), fontSize = 13.sp)
        Button(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF35C6E8), contentColor = Color(0xFF07182D))) {
            Text("Выбрать BIN-файл")
        }
        if (loading) CircularProgressIndicator(color = Color(0xFF35C6E8))
        error?.let { Text(it, color = Color(0xFFFF667A), fontSize = 13.sp) }
    }
    preview?.let { p ->
        val duplicate = p.fingerprint in importedHashes
        AlertDialog(
            onDismissRequest = { preview = null },
            containerColor = Color(0xFF102B48),
            title = { Text("Проверка резервной копии", color = Color(0xFFF2F7FC)) },
            text = {
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Операции: ${p.transactions.size}", color = Color(0xFF42D69B))
                    Text("Переводы: ${p.transfers.size}", color = Color(0xFF42D69B))
                    Text("Счета: ${p.accounts.size}", color = Color(0xFFF2F7FC))
                    Text("Категории: ${p.categories.size}", color = Color(0xFFF2F7FC))
                    Text("Удалённые записи пропущены: ${p.deletedTransactions + p.deletedTransfers}", color = Color(0xFF91A8BD), fontSize = 12.sp)
                    if (duplicate) Text("Эта резервная копия уже импортировалась.", color = Color(0xFFFF667A))
                    Text("Импорт добавит данные к текущим записям Smart Money.", color = Color(0xFF91A8BD), fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(enabled = !duplicate, onClick = { onImport(p); preview = null }) {
                    Text("Импортировать", color = Color(0xFF35C6E8))
                }
            },
            dismissButton = { TextButton(onClick = { preview = null }) { Text("Отмена", color = Color(0xFF91A8BD)) } }
        )
    }
}

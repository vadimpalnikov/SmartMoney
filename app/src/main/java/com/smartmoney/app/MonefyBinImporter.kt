package com.smartmoney.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.Base64
import java.io.File
import java.io.FileOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Read-only Monefy Pro BIN backup reader.
 *
 * The original selected file is never modified. The encrypted bytes are copied to a
 * temporary cache file, decrypted there, and opened read-only as SQLite.
 */
internal object MonefyBinImporter {
    private val backupKey = "MyDifficultPassw".toByteArray(Charsets.UTF_8)

    data class Preview(
        val transactions: List<ImportedTransaction>,
        val transfers: List<ImportedTransfer>,
        val accounts: List<ImportedAccount>,
        val categories: List<ImportedCategory>,
        val deletedTransactions: Int,
        val deletedTransfers: Int
    ) {
        val activeTransactionCount get() = transactions.size
        val activeTransferCount get() = transfers.size
    }

    data class ImportedTransaction(
        val id: String, val accountId: String, val amount: Double, val categoryId: String,
        val timestamp: Long, val note: String, val deleted: Boolean
    )
    data class ImportedTransfer(
        val id: String, val fromAccountId: String, val toAccountId: String,
        val amount: Double, val timestamp: Long, val note: String, val deleted: Boolean
    )
    data class ImportedAccount(
        val id: String, val title: String, val currencyId: Int,
        val initialAmount: Double, val createdOn: Long, val deleted: Boolean
    )
    data class ImportedCategory(
        val id: String, val title: String, val type: String,
        val icon: Int, val deleted: Boolean
    )

    fun inspect(context: Context, uri: Uri): Preview {
        val encrypted = File.createTempFile("monefy_encrypted_", ".bin", context.cacheDir)
        val decrypted = File.createTempFile("monefy_decrypted_", ".sqlite", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Не удалось открыть выбранный BIN-файл." }
                FileOutputStream(encrypted).use { output -> input.copyTo(output) }
            }
            require(encrypted.length() > 16L && encrypted.length() % 16L == 0L) {
                "Файл не похож на ожидаемую резервную копию Monefy BIN."
            }
            val cipher = Cipher.getInstance("AES/ECB/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(backupKey, "AES"))
            encrypted.inputStream().use { input ->
                FileOutputStream(decrypted).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        val plain = cipher.update(buffer, 0, count)
                        if (plain != null) output.write(plain)
                    }
                    val tail = cipher.doFinal()
                    if (tail.isNotEmpty()) output.write(tail)
                }
            }
            val header = decrypted.inputStream().use { input -> ByteArray(16).also { input.read(it) } }
            require(String(header, Charsets.US_ASCII).startsWith("SQLite format 3")) {
                "Не удалось расшифровать BIN. Файл или формат резервной копии не распознан."
            }
            return readDatabase(decrypted)
        } finally {
            encrypted.delete()
            decrypted.delete()
        }
    }

    private fun readDatabase(file: File): Preview {
        val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            db.rawQuery("PRAGMA integrity_check", null).use { c ->
                require(c.moveToFirst() && c.getString(0) == "ok") {
                    "Резервная копия повреждена: проверка SQLite не пройдена."
                }
            }
            val transactions = mutableListOf<ImportedTransaction>()
            var deletedTransactions = 0
            db.rawQuery(
                "SELECT _id, account_id, amount, amountCents, category_id, createdOn, note, deletedOn FROM transactions",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val deleted = !c.isNull(7)
                    if (deleted) deletedTransactions++
                    else transactions += ImportedTransaction(
                        id = c.getString(0) ?: "",
                        accountId = c.getString(1) ?: "",
                        amount = readAmount(c.getString(2), c.getLong(3)),
                        categoryId = c.getString(4) ?: "",
                        timestamp = c.getLong(5),
                        note = c.getString(6) ?: "",
                        deleted = false
                    )
                }
            }
            val transfers = mutableListOf<ImportedTransfer>()
            var deletedTransfers = 0
            db.rawQuery(
                "SELECT _id, accountFrom, accountTo, amount, amountCents, createdOn, note, deletedOn FROM transfers",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val deleted = !c.isNull(7)
                    if (deleted) deletedTransfers++
                    else transfers += ImportedTransfer(
                        id = c.getString(0) ?: "",
                        fromAccountId = c.getString(1) ?: "",
                        toAccountId = c.getString(2) ?: "",
                        amount = readAmount(c.getString(3), c.getLong(4)),
                        timestamp = c.getLong(5),
                        note = c.getString(6) ?: "",
                        deleted = false
                    )
                }
            }
            val accounts = mutableListOf<ImportedAccount>()
            db.rawQuery(
                "SELECT _id, title, currencyId, initialAmount, initialAmountCents, createdOn, deletedOn FROM accounts",
                null
            ).use { c ->
                while (c.moveToNext()) accounts += ImportedAccount(
                    id = c.getString(0) ?: "",
                    title = c.getString(1) ?: "Счёт",
                    currencyId = c.getInt(2),
                    initialAmount = readAmount(c.getString(3), c.getLong(4)),
                    createdOn = c.getLong(5),
                    deleted = !c.isNull(6)
                )
            }
            val categories = mutableListOf<ImportedCategory>()
            db.rawQuery(
                "SELECT _id, title, categoryType, categoryIcon, deletedOn FROM categories",
                null
            ).use { c ->
                while (c.moveToNext()) categories += ImportedCategory(
                    id = c.getString(0) ?: "",
                    title = c.getString(1) ?: "Без категории",
                    type = c.getString(2) ?: "",
                    icon = c.getInt(3),
                    deleted = !c.isNull(4)
                )
            }
            return Preview(
                transactions, transfers, accounts, categories,
                deletedTransactions, deletedTransfers
            )
        } finally {
            db.close()
        }
    }

    private fun readAmount(amount: String?, cents: Long): Double {
        if (cents != 0L) return cents / 100.0
        return amount?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
    }
}

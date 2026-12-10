package com.smartmoney.app

import android.content.Context
import android.net.Uri
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

internal object MonefyBinImport {
    data class Tx(val id:String,val accountId:String,val amount:Double,val categoryId:String,val time:Long,val note:String,val income:Boolean)
    data class Account(val id:String,val name:String,val currency:String,val opening:Double)
    data class Category(val id:String,val name:String,val type:String)
    data class Transfer(val id:String,val from:String,val to:String,val amount:Double,val time:Long,val note:String)
    data class Preview(val fingerprint:String,val transactions:List<Tx>,val accounts:List<Account>,val categories:List<Category>,val transfers:List<Transfer>,val deletedTransactions:Int,val deletedTransfers:Int)

    fun inspect(context:Context,uri:Uri):Preview {
        val enc=File.createTempFile("mny_enc_",".bin",context.cacheDir)
        val dec=File.createTempFile("mny_dec_",".sqlite",context.cacheDir)
        try {
            val md=MessageDigest.getInstance("SHA-256")
            context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Не удалось открыть BIN-файл." }
                FileOutputStream(enc).use { out ->
                    val b=ByteArray(65536)
                    while(true){ val n=input.read(b); if(n<0) break; md.update(b,0,n); out.write(b,0,n) }
                }
            }
            require(enc.length()>16 && enc.length()%16L==0L) { "Файл не похож на Monefy BIN." }
            val cipher=Cipher.getInstance("AES/ECB/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE,SecretKeySpec("MyDifficultPassw".toByteArray(Charsets.UTF_8),"AES"))
            enc.inputStream().use { input -> FileOutputStream(dec).use { out ->
                val b=ByteArray(65536)
                while(true){val n=input.read(b);if(n<0)break;cipher.update(b,0,n)?.let{out.write(it)}}
                cipher.doFinal().let{out.write(it)}
            }}
            val header=dec.inputStream().use{ByteArray(16).also{b->it.read(b)}}
            require(String(header,Charsets.US_ASCII).startsWith("SQLite format 3")) { "Не удалось расшифровать Monefy BIN." }
            return readDb(dec,md.digest().joinToString(""){"%02x".format(it)})
        } finally { enc.delete(); dec.delete() }
    }

    private fun amount(value:String?,cents:Long)=if(cents!=0L)cents/100.0 else value?.replace(',','.')?.toDoubleOrNull()?:0.0

    private fun readDb(file:File,hash:String):Preview {
        val db=SQLiteDatabase.openDatabase(file.absolutePath,null,SQLiteDatabase.OPEN_READONLY)
        try {
            db.rawQuery("PRAGMA integrity_check",null).use{check(it.moveToFirst()&&it.getString(0)=="ok"){"База Monefy повреждена."}}
            val cats=mutableListOf<Category>()
            val catMap=mutableMapOf<String,Category>()
            db.rawQuery("SELECT _id,title,categoryType,deletedOn FROM categories",null).use{c->while(c.moveToNext()){
                if(c.isNull(3)){val x=Category(c.getString(0)?: "",c.getString(1)?: "Другое",c.getString(2)?: "Expense");cats+=x;catMap[x.id]=x}
            }}
            val accounts=mutableListOf<Account>()
            db.rawQuery("SELECT a._id,a.title,COALESCE(cur.alphabeticCode,'UAH'),a.initialAmount,a.initialAmountCents FROM accounts a LEFT JOIN Currency cur ON cur._id=a.currencyId WHERE a.deletedOn IS NULL",null).use{c->while(c.moveToNext()){
                accounts+=Account(c.getString(0)?: "",c.getString(1)?: "Счёт",c.getString(2)?: "UAH",amount(c.getString(3),c.getLong(4)))
            }}
            val tx=mutableListOf<Tx>();var delTx=0
            db.rawQuery("SELECT _id,account_id,amount,amountCents,category_id,createdOn,note,deletedOn FROM transactions",null).use{c->while(c.moveToNext()){
                if(!c.isNull(7)) { delTx++ } else {
                    val cid=c.getString(4)?: ""
                    tx+=Tx(c.getString(0)?: "",c.getString(1)?: "",amount(c.getString(2),c.getLong(3)),cid,c.getLong(5),c.getString(6)?: "",catMap[cid]?.type.equals("Income",true))
                }
            }}
            val transfers=mutableListOf<Transfer>();var delTr=0
            db.rawQuery("SELECT _id,accountFrom,accountTo,amount,amountCents,createdOn,note,deletedOn FROM transfers",null).use{c->while(c.moveToNext()){
                if(!c.isNull(7)) { delTr++ } else {
                    transfers+=Transfer(c.getString(0)?: "",c.getString(1)?: "",c.getString(2)?: "",amount(c.getString(3),c.getLong(4)),c.getLong(5),c.getString(6)?: "")
                }
            }}
            return Preview(hash,tx,accounts,cats,transfers,delTx,delTr)
        } finally { db.close() }
    }
}

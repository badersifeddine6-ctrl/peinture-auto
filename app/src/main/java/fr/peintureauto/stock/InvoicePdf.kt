package fr.peintureauto.stock

import android.content.Context
import android.net.Uri
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object InvoicePdf {
    fun write(
        context: Context,
        uri: Uri,
        client: String,
        product: Product,
        quantity: Int
    ) {
        require(quantity > 0)
        val document = PdfDocument()
        val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val canvas = page.canvas
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 16f }
        val currency = NumberFormat.getCurrencyInstance(Locale.FRANCE)
        val date = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(Date())

        paint.textSize = 28f
        paint.isFakeBoldText = true
        canvas.drawText("FACTURE", 48f, 76f, paint)
        paint.textSize = 14f
        paint.isFakeBoldText = false
        canvas.drawText("Magasin de peinture automobile", 48f, 108f, paint)
        canvas.drawText("Date : $date", 48f, 150f, paint)
        canvas.drawText("Client : ${client.ifBlank { "Client comptoir" }}", 48f, 180f, paint)
        canvas.drawText("Désignation", 48f, 250f, paint)
        canvas.drawText("Qté", 345f, 250f, paint)
        canvas.drawText("Prix unit.", 405f, 250f, paint)
        canvas.drawText("Total", 500f, 250f, paint)
        canvas.drawLine(48f, 262f, 547f, 262f, paint)
        canvas.drawText(product.name.take(34), 48f, 292f, paint)
        canvas.drawText(quantity.toString(), 345f, 292f, paint)
        canvas.drawText(currency.format(product.unitPriceCents / 100.0), 405f, 292f, paint)
        canvas.drawText(currency.format(product.unitPriceCents * quantity / 100.0), 500f, 292f, paint)
        canvas.drawLine(48f, 314f, 547f, 314f, paint)
        paint.isFakeBoldText = true
        canvas.drawText(
            "Total à payer : ${currency.format(product.unitPriceCents * quantity / 100.0)}",
            345f,
            354f,
            paint
        )
        paint.isFakeBoldText = false
        paint.textSize = 11f
        canvas.drawText("Document généré hors ligne — Peinture Auto Stock", 48f, 790f, paint)
        document.finishPage(page)
        try {
            context.contentResolver.openOutputStream(uri)?.use(document::writeTo)
                ?: error("Impossible d’écrire le fichier PDF.")
        } finally {
            document.close()
        }
    }
}

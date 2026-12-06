package com.example.hellocompose.documents

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import kotlin.math.min

/** Импорт PDF/TXT в filesDir/documents и извлечение текста. */
object DocumentImporter {

    private const val MAX_BYTES = 20L * 1024 * 1024
    private const val MAX_CHARS = 200_000
    private const val MAX_PDF_PAGES = 300

    fun import(context: Context, uri: Uri): DocumentAttachment {
        PDFBoxResourceLoader.init(context)
        val resolver = context.contentResolver
        val displayName = resolver.query(uri, null, null, null, null)?.use { cursor ->
            val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
        }?.takeIf { it.isNotBlank() } ?: "Документ"
        val mime = resolver.getType(uri).orEmpty()
        val isPdf = mime.contains("pdf", ignoreCase = true) ||
            displayName.endsWith(".pdf", ignoreCase = true)

        val dir = File(context.filesDir, "documents").apply { mkdirs() }
        val id = UUID.randomUUID().toString()
        val original = File(dir, "$id.${if (isPdf) "pdf" else "txt"}")
        copyLimited(context, uri, original)

        val textFile = File(dir, "$id.txt")
        var pages = 1
        val text: String = try {
            if (isPdf) {
                extractPdf(original).also { pages = it.second }.first
            } else {
                DocumentText.decode(original.readBytes())
            }
        } catch (e: Exception) {
            original.delete()
            throw IOException("Не удалось прочитать документ: ${e.message}", e)
        }
        val clean = DocumentText.clean(text, MAX_CHARS)
        textFile.writeText(clean)

        return DocumentRepository.add(
            DocumentAttachment(
                id = id,
                name = displayName.take(120),
                sourcePath = "documents/${original.name}",
                textPath = "documents/${textFile.name}",
                chars = clean.length,
                pages = pages,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    private fun copyLimited(context: Context, uri: Uri, target: File) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Не удалось открыть файл")
        input.use { source ->
            FileOutputStream(target).use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = source.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_BYTES) {
                        target.delete()
                        throw IOException("Файл больше 20 МБ")
                    }
                    out.write(buffer, 0, read)
                }
            }
        }
    }

    private fun extractPdf(file: File): Pair<String, Int> {
        var document: PDDocument? = null
        return try {
            document = PDDocument.load(file)
            val pages = document.numberOfPages
            val stripper = PDFTextStripper().apply {
                sortByPosition = true
                startPage = 1
                endPage = min(MAX_PDF_PAGES, pages)
            }
            stripper.getText(document) to pages
        } finally {
            runCatching { document?.close() }
                .onFailure { Timber.w(it, "Cannot close PDF") }
        }
    }
}

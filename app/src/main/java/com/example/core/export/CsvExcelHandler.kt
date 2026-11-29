package com.example.core.export

import android.content.Context
import android.net.Uri
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.domain.model.ProfitAnalyticsRow
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CsvExcelHandler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    /**
     * Parses CSV (UTF-8 / Excel CSV) with columns:
     * name,sku,barcode,categoryName,retailUnit,wholesaleUnit,unitsPerWholesale,purchasePrice,purchaseCurrency,wholesalePrice,wholesaleCurrency,retailPrice,retailCurrency,quantity,minAlert
     */
    suspend fun parseProductsCsv(
        uri: Uri,
        categories: List<CategoryEntity>,
        createdBy: String
    ): Result<List<ProductEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val defaultCatId = categories.firstOrNull()?.id
                ?: error("لا توجد تصنيفات متاحة في المتجر")
            val result = mutableListOf<ProductEntity>()

            context.contentResolver.openInputStream(uri)?.use { stream ->
                val reader = BufferedReader(InputStreamReader(stream, Charsets.UTF_8))
                var lineIndex = 0
                reader.forEachLine { rawLine ->
                    val line = rawLine.removePrefix("\uFEFF").trim()
                    if (line.isBlank()) return@forEachLine
                    lineIndex++
                    // Skip header row if first cell matches known header names
                    val cols = splitCsvLine(line)
                    if (lineIndex == 1 && (cols.firstOrNull()?.contains("اسم") == true ||
                            cols.firstOrNull()?.equals("name", ignoreCase = true) == true)
                    ) {
                        return@forEachLine
                    }
                    val name = cols.getOrNull(0)?.trim().orEmpty()
                    if (name.isBlank()) return@forEachLine

                    val sku = cols.getOrNull(1)?.trim().orEmpty().ifBlank { "SKU-${System.currentTimeMillis()}-$lineIndex" }
                    val barcode = cols.getOrNull(2)?.trim()?.takeIf { it.isNotBlank() }
                    val catName = cols.getOrNull(3)?.trim().orEmpty()
                    val catId = categories.firstOrNull { it.name.equals(catName, ignoreCase = true) }?.id ?: defaultCatId
                    val retailUnit = cols.getOrNull(4)?.trim().orEmpty().ifBlank { "قطعة" }
                    val wholesaleUnit = cols.getOrNull(5)?.trim().orEmpty().ifBlank { "كرتونة" }
                    val unitsPerWholesale = cols.getOrNull(6)?.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1.0
                    val purchasePrice = cols.getOrNull(7)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    val purchaseCurr = normalizeCurrency(cols.getOrNull(8))
                    val wholesalePrice = cols.getOrNull(9)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: purchasePrice
                    val wholesaleCurr = normalizeCurrency(cols.getOrNull(10), purchaseCurr)
                    val retailPrice = cols.getOrNull(11)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: wholesalePrice
                    val retailCurr = normalizeCurrency(cols.getOrNull(12), purchaseCurr)
                    val qty = cols.getOrNull(13)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    val minAlert = cols.getOrNull(14)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 5.0

                    result += ProductEntity(
                        name = name,
                        sku = sku,
                        barcode = barcode,
                        categoryId = catId,
                        retailUnit = retailUnit,
                        wholesaleUnit = wholesaleUnit,
                        unitsPerWholesale = unitsPerWholesale,
                        purchasePrice = purchasePrice,
                        purchaseCurrency = purchaseCurr,
                        wholesalePrice = wholesalePrice,
                        wholesaleCurrency = wholesaleCurr,
                        retailPrice = retailPrice,
                        retailCurrency = retailCurr,
                        quantity = qty,
                        minAlertQuantity = minAlert,
                        createdBy = createdBy
                    )
                }
            } ?: error("تعذر فتح الملف المختار")

            result
        }
    }

    suspend fun exportProfitReportCsv(
        uri: Uri,
        rows: List<ProfitAnalyticsRow>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val sb = StringBuilder("\uFEFF") // UTF-8 BOM for Arabic Excel compatibility
            sb.append("الصنف/التصنيف,التصنيف الفرعي,الكمية المباعة,المبيعات USD,التكلفة USD,الربح USD,نسبة الربح %\n")
            rows.forEach { r ->
                sb.append("\"${r.title.replace("\"", "\"\"")}\",")
                sb.append("\"${r.subtitle.replace("\"", "\"\"")}\",")
                sb.append("${r.soldQty},${r.revenueUsd},${r.costUsd},${r.profitUsd},${r.marginPercent}\n")
            }
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(sb.toString().toByteArray(Charsets.UTF_8))
            } ?: error("تعذر الكتابة إلى ملف التصدير")
            Unit
        }
    }

    private fun normalizeCurrency(raw: String?, fallback: String = "USD"): String {
        val v = raw?.trim()?.uppercase().orEmpty()
        return when {
            v == "SYP" || v.contains("ليرة") || v.contains("ل.س") -> "SYP"
            v == "USD" || v.contains("دولار") || v == "$" -> "USD"
            else -> fallback
        }
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result += cur.toString()
                    cur.clear()
                }
                else -> cur.append(ch)
            }
        }
        result += cur.toString()
        return result
    }
}

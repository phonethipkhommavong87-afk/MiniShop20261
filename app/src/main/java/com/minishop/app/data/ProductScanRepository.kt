package com.minishop.app.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.minishop.app.model.AppLanguage
import com.minishop.app.model.Product
import com.minishop.app.model.ScanMatchResult
import com.minishop.app.model.ScanUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "ProductScanRepo"

class ProductScanRepository {

    private val scanSchema = Schema.obj(
        properties = mapOf(
            "detectedItem" to Schema.string(description = "Concise description of the item visible in the photo"),
            "keywords" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 short visual keywords"
            ),
            "matches" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "productId" to Schema.string(description = "Exact matching product id from catalog"),
                        "similarityScore" to Schema.integer(description = "Similarity score from 0 to 100"),
                        "reason" to Schema.string(description = "Short explanation why this product matches")
                    )
                ),
                description = "Up to 4 closest catalog matches ordered by similarityScore descending"
            )
        )
    )

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = scanSchema
            }
        )
    }

    suspend fun scanProductPhoto(
        bitmap: Bitmap,
        catalog: List<Product>,
        language: AppLanguage
    ): ScanUiState {
        if (catalog.isEmpty()) {
            return ScanUiState.Error("Catalog is empty")
        }
        val langName = when (language) {
            AppLanguage.LO -> "Lao"
            AppLanguage.TH -> "Thai"
            AppLanguage.EN -> "English"
            AppLanguage.ZH -> "Chinese"
        }
        val catalogJson = JSONArray().apply {
            catalog.take(40).forEach { p ->
                put(
                    JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name)
                        put("nameEn", p.nameEn)
                        put("category", p.category)
                        put("specs", p.specs)
                    }
                )
            }
        }
        val prompt = """
            You are a visual product matcher for Mini Shop.
            Examine the uploaded image and match it to the closest products in this catalog:
            $catalogJson

            Write detectedItem and each match's reason in $langName.
            Each productId MUST exactly match one of the catalog ids above.
            Return up to 4 matches ordered from highest similarityScore (0-100) to lowest.
        """.trimIndent()

        return try {
            val response = withTimeout(60_000L) {
                model.generateContent(
                    content {
                        image(bitmap)
                        text(prompt)
                    }
                )
            }
            val rawJson = response.text
                ?: return ScanUiState.Error("Gemini returned an empty response.")
            val json = JSONObject(rawJson)
            val detected = json.optString("detectedItem", "")
            val keywordsArr = json.optJSONArray("keywords") ?: JSONArray()
            val keywords = (0 until keywordsArr.length()).mapNotNull { idx ->
                keywordsArr.optString(idx).takeIf { it.isNotBlank() }
            }
            val matchesArr = json.optJSONArray("matches") ?: JSONArray()
            val catalogById = catalog.associateBy { it.id }
            val matches = (0 until matchesArr.length()).mapNotNull { idx ->
                val m = matchesArr.optJSONObject(idx) ?: return@mapNotNull null
                val pid = m.optString("productId")
                val product = catalogById[pid] ?: return@mapNotNull null
                val score = m.optInt("similarityScore", 75).coerceIn(0, 100)
                val reason = m.optString("reason", "")
                ScanMatchResult(product = product, similarityScore = score, reason = reason)
            }.sortedByDescending { it.similarityScore }

            ScanUiState.Success(
                detectedItem = detected,
                keywords = keywords,
                matches = matches
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Product scan timed out", e)
            ScanUiState.Error("AI scan timed out after 60 seconds. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI visual scan failed", e)
            ScanUiState.Error(e.localizedMessage ?: "Visual product scan failed.")
        }
    }
}

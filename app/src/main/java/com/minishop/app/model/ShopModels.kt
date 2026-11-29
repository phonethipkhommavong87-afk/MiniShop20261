package com.minishop.app.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties

enum class AppLanguage(val code: String, val nativeLabel: String, val flag: String) {
    LO("lo", "ພາສາລາວ", "\uD83C\uDDF1\uD83C\uDDE6"),
    TH("th", "ภาษาไทย", "\uD83C\uDDF9\uD83C\uDDED"),
    EN("en", "English", "\uD83C\uDDEC\uD83C\uDDE7"),
    ZH("zh", "中文", "\uD83C\uDDE8\uD83C\uDDF3");

    companion object {
        fun fromCode(raw: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: LO
    }
}

enum class AppCurrency(val code: String, val symbol: String, val flag: String) {
    LAK("LAK", "₭", "\uD83C\uDDF1\uD83C\uDDE6"),
    THB("THB", "฿", "\uD83C\uDDF9\uD83C\uDDED"),
    USD("USD", "$", "\uD83C\uDDFA\uD83C\uDDF8"),
    CNY("CNY", "¥", "\uD83C\uDDE8\uD83C\uDDF3");

    companion object {
        fun fromCode(raw: String?): AppCurrency =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: LAK
    }
}

enum class ProductCategory(val id: String) {
    ALL("all"),
    CLOTHING("clothing"),
    DRINKWARE("drinkware"),
    AUDIO_TECH("audio-tech"),
    BAGS("bags"),
    HOME_LIVING("home-living");

    companion object {
        fun fromId(raw: String?): ProductCategory =
            entries.firstOrNull { it.id == raw } ?: HOME_LIVING
    }
}

enum class CollectionFilter(val id: String) {
    ALL("all"),
    PROMOTION("promotion"),
    BEST_SELLER("best-seller"),
    TRENDING("trending"),
    NEW_ARRIVAL("new-arrival");

    companion object {
        fun fromId(raw: String?): CollectionFilter =
            entries.firstOrNull { it.id == raw } ?: ALL
    }
}

enum class PaymentMethod(val id: String, val shortName: String) {
    BCEL_ONE("bcel_one", "BCEL One"),
    LDB("ldb", "LDB"),
    JDB("jdb", "JDB"),
    INDOCHINA("indochina", "INDOCHINA");

    companion object {
        fun fromId(raw: String?): PaymentMethod =
            entries.firstOrNull { it.id == raw } ?: BCEL_ONE
    }
}

enum class OrderFulfillmentStage(val id: String) {
    PENDING_PAYMENT("pending_payment"),
    PAID("paid"),
    PACKING("packing"),
    SHIPPING("shipping"),
    DELIVERED("delivered"),
    CANCELLED("cancelled");

    companion object {
        fun fromId(raw: String?): OrderFulfillmentStage =
            entries.firstOrNull { it.id == raw } ?: PENDING_PAYMENT
    }
}

enum class CartHubTab(val id: String) {
    CART("cart"),
    PAYMENT("payment"),
    PACKING("packing"),
    SHIPPING("shipping"),
    HISTORY("history")
}

@Keep
@IgnoreExtraProperties
data class ProductVariant(
    val id: String = "sky-blue",
    val colorKey: String = "sky",
    val label: String = "ສີຟ້າອ່ອນ",
    val colorHex: String = "#38BDF8"
)

@Keep
@IgnoreExtraProperties
data class ProductSize(
    val id: String = "size-m",
    val label: String = "M",
    val dimensionText: String = "",
    val priceDelta: Long = 0L,
    val scaleFactor: Double = 1.0
)

@Keep
@IgnoreExtraProperties
data class Product(
    val id: String = "",
    val sku: String = "",
    val name: String = "",
    val nameEn: String = "",
    val nameTh: String = "",
    val nameZh: String = "",
    val category: String = "clothing",
    val categoryLabel: String = "",
    val price: Long = 0L,
    val originalPrice: Long? = null,
    val discountPercent: Int? = null,
    val buyOneGetOne: Boolean = false,
    val soldCount: Int = 120,
    val collectionTags: List<String> = emptyList(),
    val stock: Int = 20,
    val promotion: String = "",
    val image: String = "",
    val storeId: String? = null,
    val description: String = "",
    val specs: String = "",
    val variants: List<ProductVariant> = emptyList(),
    val sizes: List<ProductSize> = emptyList()
) {
    fun localizedName(lang: AppLanguage): String = when (lang) {
        AppLanguage.LO -> name
        AppLanguage.TH -> nameTh.ifBlank { name }
        AppLanguage.EN -> nameEn.ifBlank { name }
        AppLanguage.ZH -> nameZh.ifBlank { nameEn.ifBlank { name } }
    }
}

@Keep
@IgnoreExtraProperties
data class StoreProfile(
    val id: String = "",
    val name: String = "",
    val city: Map<String, String> = emptyMap(),
    val logoUrl: String? = null
) {
    fun localizedCity(lang: AppLanguage): String =
        city[lang.code] ?: city["lo"] ?: city["en"] ?: "Vientiane"
}

data class ProductReview(
    val id: String,
    val reviewerName: String,
    val rating: Int,
    val dateLabel: String,
    val variantBought: String,
    val comment: String
)

data class ProductStoreMeta(
    val store: StoreProfile,
    val rating: Double,
    val soldCount: Int,
    val reviewCount: Int,
    val reviews: List<ProductReview>
)

@Keep
@IgnoreExtraProperties
data class CartItem(
    val product: Product = Product(),
    val variant: ProductVariant = ProductVariant(),
    val selectedSize: ProductSize? = null,
    val quantity: Int = 1
) {
    val itemKey: String
        get() = "${product.id}__${variant.id}__${selectedSize?.id ?: "std"}"

    val unitPrice: Long
        get() = product.price + (selectedSize?.priceDelta ?: 0L)
}

@Keep
@IgnoreExtraProperties
data class SavedAddress(
    val id: String = "",
    val label: String = "",
    val carrierId: String = "hal",
    val province: String = "",
    val district: String = "",
    val branchName: String = "",
    val shippingBranch: String = ""
)

@Keep
@IgnoreExtraProperties
data class SavedBankAccount(
    val id: String = "",
    val bankId: String = "bcel_one",
    val bankName: String = "BCEL One",
    val accountName: String = "",
    val accountNumber: String = "",
    val createdAt: String = ""
)

@Keep
@IgnoreExtraProperties
data class CustomerProfile(
    val customerId: String = "",
    val fullName: String = "",
    val phone: String = "",
    val avatarUrl: String? = null,
    val otpVerified: Boolean = true,
    val termsAccepted: Boolean = true,
    val registeredAt: String = "",
    val addresses: List<SavedAddress> = emptyList(),
    val bankAccounts: List<SavedBankAccount> = emptyList()
)

@Keep
@IgnoreExtraProperties
data class OrderItem(
    val productId: String = "",
    val sku: String = "",
    val name: String = "",
    val variant: String = "",
    val quantity: Int = 1,
    val unitPrice: Long = 0L,
    val image: String? = null,
    val storeId: String? = null,
    val storeName: String? = null
)

@Keep
@IgnoreExtraProperties
data class OrderReview(
    val rating: Int = 5,
    val comment: String = "",
    val reviewedAt: String = "",
    val reviewerName: String = ""
)

@Keep
@IgnoreExtraProperties
data class OrderRecord(
    val orderId: String = "",
    val ownerUid: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val orderDate: String = "",
    val orderTimestamp: Long = 0L,
    val carrierId: String? = null,
    val province: String = "",
    val district: String? = null,
    val branchName: String? = null,
    val shippingBranch: String = "",
    val note: String? = null,
    val itemsSummary: String = "",
    val items: List<OrderItem> = emptyList(),
    val subtotal: Long = 0L,
    val systemFee: Long = 0L,
    val shippingFee: Long = 0L,
    val total: Long = 0L,
    val paymentMethod: String = "bcel_one",
    val paymentMethodLabel: String = "BCEL One",
    val paymentAccountUsed: String = "",
    val paymentStatus: String = "ລໍຖ້າຊຳລະ",
    val paymentApprovalState: String = "waiting",
    val fulfillmentStage: String = "pending_payment",
    val paidAt: String? = null,
    val deliveredAt: String? = null,
    val cancelledAt: String? = null,
    val adminStatusNote: String? = null,
    val receiptVerifyCode: String? = null,
    val paymentSlipUrl: String? = null,
    val paymentSlipNote: String? = null,
    val review: OrderReview? = null,
    val trackingStatus: String = "ຮ້ານຄ້າຮັບອໍເດີ້ແລ້ວ",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BankAccountSettings(
    val bankId: String = "bcel_one",
    val bankName: String = "BCEL One",
    val accountName: String = "Mini Shop Laos",
    val accountNumber: String = "010120001234567",
    val qrCodeImageUrl: String = "local://img_default_qr"
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    val id: String = "",
    val title: String = "",
    val body: String = "",
    val timeLabel: String = "",
    val read: Boolean = false,
    val createdAt: Long = 0L
)

data class CloudWorkspaceState(
    val cart: List<CartItem> = emptyList(),
    val welcomeCouponClaimed: Boolean = false,
    val language: AppLanguage = AppLanguage.LO,
    val notifications: List<AppNotification> = emptyList()
)

data class CheckoutTotals(
    val selectedLineCount: Int = 0,
    val totalUnits: Int = 0,
    val subtotal: Long = 0L,
    val discountAmount: Long = 0L,
    val discountedSubtotal: Long = 0L,
    val systemFee: Long = 0L,
    val shippingFee: Long = 0L,
    val total: Long = 0L
)

data class ScanMatchResult(
    val product: Product,
    val similarityScore: Int,
    val reason: String
)

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data object Loading : ScanUiState
    data class Success(
        val detectedItem: String,
        val keywords: List<String>,
        val matches: List<ScanMatchResult>
    ) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

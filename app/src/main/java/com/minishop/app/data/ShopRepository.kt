package com.minishop.app.data

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.minishop.app.R
import com.minishop.app.firebase.OperationType
import com.minishop.app.firebase.handleFirestoreError
import com.minishop.app.firebase.isVerifiedBootstrappedAdmin
import com.minishop.app.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ShopRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun sanitizeId(raw: String, prefix: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_-]"), "").take(64)
        return if (cleaned.length >= 3) cleaned else "$prefix-${System.currentTimeMillis()}"
    }

    private fun nowFormatted(): String =
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date())

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.withoutNulls(): Map<String, Any> =
        filterValues { it != null } as Map<String, Any>

    suspend fun ensureUserInitialized(
        displayName: String,
        avatarUrl: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val userPath = "users/$uid"
        val privatePath = "users/$uid/private/profile"
        val statePath = "users/$uid/state/workspace"
        return try {
            val userRef = db.collection("users").document(uid)
            val privateRef = userRef.collection("private").document("profile")
            val stateRef = userRef.collection("state").document("workspace")

            val safeCustomerId = sanitizeId("CUS-${uid.take(8)}", "CUS")
            val safeName = displayName.ifBlank { "Mini Shop Member" }.take(120)
            val safeAvatar = avatarUrl?.take(200000)?.takeIf { it.isNotBlank() }

            val userSnap = userRef.get().await()
            val resolvedCustomerId = userSnap.getString("customerId") ?: safeCustomerId
            if (!userSnap.exists()) {
                val publicPayload = mapOf(
                    "uid" to uid,
                    "customerId" to resolvedCustomerId,
                    "displayName" to safeName,
                    "avatarUrl" to safeAvatar,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).withoutNulls()
                userRef.set(publicPayload).await()
            }

            val privSnap = privateRef.get().await()
            if (!privSnap.exists()) {
                val privPayload = mapOf(
                    "ownerUid" to uid,
                    "customerId" to resolvedCustomerId,
                    "fullName" to safeName,
                    "phone" to "0200000000",
                    "avatarUrl" to safeAvatar,
                    "otpVerified" to true,
                    "termsAccepted" to true,
                    "registeredAt" to nowFormatted(),
                    "addresses" to emptyList<Map<String, Any>>(),
                    "bankAccounts" to emptyList<Map<String, Any>>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).withoutNulls()
                privateRef.set(privPayload).await()
            }

            val stateSnap = stateRef.get().await()
            if (!stateSnap.exists()) {
                val statePayload = mapOf(
                    "ownerUid" to uid,
                    "customerId" to resolvedCustomerId,
                    "cart" to emptyList<Map<String, Any>>(),
                    "welcomeCouponClaimed" to false,
                    "language" to "lo",
                    "notifications" to emptyList<Map<String, Any>>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                stateRef.set(statePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$userPath / $privatePath / $statePath")
            Result.failure(e)
        }
    }

    fun observeProfile(uid: String): Flow<CustomerProfile?> = flow {
        val path = "users/$uid/private/profile"
        emitAll(
            db.collection("users").document(uid).collection("private").document("profile")
                .snapshots()
                .map { snap -> if (snap.exists()) parseProfile(snap) else null }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeWorkspace(uid: String): Flow<CloudWorkspaceState> = flow {
        val path = "users/$uid/state/workspace"
        emitAll(
            db.collection("users").document(uid).collection("state").document("workspace")
                .snapshots()
                .map { snap -> if (snap.exists()) parseWorkspace(snap) else CloudWorkspaceState() }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeOrders(uid: String, isAdmin: Boolean): Flow<List<OrderRecord>> = flow {
        val path = "orders"
        val query = if (isAdmin && auth.currentUser.isVerifiedBootstrappedAdmin()) {
            db.collection("orders")
        } else {
            db.collection("orders").whereEqualTo("ownerUid", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.documents.map { parseOrder(it) }
                        .sortedByDescending { it.orderTimestamp }
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeProducts(): Flow<List<Product>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("products")
                .snapshots()
                .map { snap -> snap.documents.mapNotNull { parseProduct(it) } }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, "products")
                    }
                    throw error
                }
        )
    }

    fun observeBankSettings(): Flow<BankAccountSettings?> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("settings").document("receiving_bank")
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null else BankAccountSettings(
                        bankId = snap.getString("bankId") ?: "bcel_one",
                        bankName = snap.getString("bankName") ?: "BCEL One",
                        accountName = snap.getString("accountName") ?: "Mini Shop Laos",
                        accountNumber = snap.getString("accountNumber") ?: "",
                        qrCodeImageUrl = snap.getString("qrCodeImageUrl") ?: "local://img_default_qr"
                    )
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, "settings/receiving_bank")
                    }
                    throw error
                }
        )
    }

    suspend fun updateProfile(profile: CustomerProfile): Result<Unit> {
        var path = "users/unauthenticated/private/profile"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val privateRef = userRef.collection("private").document("profile")
            path = privateRef.path

            val safeName = profile.fullName.trim().ifBlank { "Mini Shop Member" }.take(120)
            val safePhone = profile.phone.trim().let { if (it.length >= 6) it.take(32) else "0200000000" }

            val publicUpdate = mapOf(
                "displayName" to safeName,
                "avatarUrl" to profile.avatarUrl?.take(200000),
                "updatedAt" to FieldValue.serverTimestamp()
            ).withoutNulls()
            userRef.update(publicUpdate).await()

            val addressMaps = profile.addresses.take(3).map { addr ->
                mapOf(
                    "id" to addr.id.ifBlank { "addr-${System.currentTimeMillis()}" },
                    "label" to addr.label.take(120),
                    "carrierId" to addr.carrierId,
                    "province" to addr.province.take(120),
                    "district" to addr.district.take(120),
                    "branchName" to addr.branchName.take(200),
                    "shippingBranch" to addr.shippingBranch.take(240)
                )
            }
            val bankMaps = profile.bankAccounts.take(1).map { b ->
                mapOf(
                    "id" to b.id.ifBlank { "bank-${System.currentTimeMillis()}" },
                    "bankId" to b.bankId,
                    "bankName" to b.bankName.take(120),
                    "accountName" to b.accountName.take(120),
                    "accountNumber" to b.accountNumber.take(64),
                    "createdAt" to b.createdAt.ifBlank { nowFormatted() }
                )
            }

            val privUpdate = mapOf(
                "fullName" to safeName,
                "phone" to safePhone,
                "addresses" to addressMaps,
                "bankAccounts" to bankMaps,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            privateRef.update(privUpdate).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveWorkspaceState(state: CloudWorkspaceState): Result<Unit> {
        var path = "users/unauthenticated/state/workspace"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("state").document("workspace")
            path = ref.path

            val cartMaps = state.cart.take(50).map { item ->
                mapOf(
                    "productId" to item.product.id,
                    "productName" to item.product.name,
                    "productNameEn" to item.product.nameEn,
                    "productSku" to item.product.sku,
                    "productImage" to item.product.image,
                    "productPrice" to item.product.price,
                    "productCategory" to item.product.category,
                    "variantId" to item.variant.id,
                    "variantLabel" to item.variant.label,
                    "variantColorHex" to item.variant.colorHex,
                    "sizeId" to (item.selectedSize?.id ?: ""),
                    "sizeLabel" to (item.selectedSize?.label ?: ""),
                    "sizePriceDelta" to (item.selectedSize?.priceDelta ?: 0L),
                    "sizeScaleFactor" to (item.selectedSize?.scaleFactor ?: 1.0),
                    "quantity" to item.quantity
                )
            }
            val notifMaps = state.notifications.take(50).map { n ->
                mapOf(
                    "id" to n.id,
                    "title" to n.title,
                    "body" to n.body,
                    "timeLabel" to n.timeLabel,
                    "read" to n.read,
                    "createdAt" to n.createdAt
                )
            }

            ref.update(
                mapOf(
                    "cart" to cartMaps,
                    "welcomeCouponClaimed" to state.welcomeCouponClaimed,
                    "language" to state.language.code,
                    "notifications" to notifMaps,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createOrder(order: OrderRecord): Result<OrderRecord> {
        var path = "orders"
        return try {
            val uid = requireUserId()
            val orderId = sanitizeId(order.orderId, "MS")
            val ref = db.collection("orders").document(orderId)
            path = ref.path

            val safeCustomerId = sanitizeId(order.customerId, "CUS")
            val safeName = order.customerName.trim().ifBlank { "Mini Shop Member" }.take(120)
            val safePhone = order.customerPhone.trim().let { if (it.length >= 6) it.take(32) else "0200000000" }

            val itemMaps = order.items.take(50).map { it ->
                mapOf(
                    "productId" to it.productId,
                    "sku" to it.sku,
                    "name" to it.name,
                    "variant" to it.variant,
                    "quantity" to it.quantity,
                    "unitPrice" to it.unitPrice,
                    "image" to it.image,
                    "storeId" to it.storeId,
                    "storeName" to it.storeName
                ).withoutNulls()
            }

            val payload = mapOf(
                "orderId" to orderId,
                "ownerUid" to uid,
                "customerId" to safeCustomerId,
                "customerName" to safeName,
                "customerPhone" to safePhone,
                "orderDate" to order.orderDate.take(64),
                "orderTimestamp" to order.orderTimestamp,
                "carrierId" to order.carrierId?.take(32),
                "province" to order.province.take(120),
                "district" to order.district?.take(120),
                "branchName" to order.branchName?.take(200),
                "shippingBranch" to order.shippingBranch.take(240),
                "note" to order.note?.take(400),
                "itemsSummary" to order.itemsSummary.take(1000),
                "items" to itemMaps,
                "subtotal" to order.subtotal.coerceAtLeast(0L),
                "systemFee" to order.systemFee.coerceAtLeast(0L),
                "shippingFee" to order.shippingFee.coerceAtLeast(0L),
                "total" to order.total.coerceAtLeast(0L),
                "paymentMethod" to order.paymentMethod,
                "paymentMethodLabel" to order.paymentMethodLabel.take(120),
                "paymentAccountUsed" to order.paymentAccountUsed.take(240),
                "paymentStatus" to "ລໍຖ້າຊຳລະ",
                "paymentApprovalState" to "waiting",
                "fulfillmentStage" to "pending_payment",
                "paymentSlipUrl" to order.paymentSlipUrl?.take(350000),
                "paymentSlipNote" to order.paymentSlipNote?.take(200),
                "trackingStatus" to "ຮ້ານຄ້າຮັບອໍເດີ້ແລ້ວ",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).withoutNulls()

            ref.set(payload).await()
            Result.success(order.copy(orderId = orderId, ownerUid = uid, customerId = safeCustomerId))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun attachPaymentSlip(orderId: String, slipDataUrl: String, note: String): Result<Unit> {
        val safeId = sanitizeId(orderId, "MS")
        val path = "orders/$safeId"
        return try {
            requireUserId()
            db.collection("orders").document(safeId).update(
                mapOf(
                    "paymentSlipUrl" to slipDataUrl.take(350000),
                    "paymentSlipNote" to note.take(200),
                    "paymentApprovalState" to "waiting",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun confirmDeliveryReceived(orderId: String): Result<Unit> {
        val safeId = sanitizeId(orderId, "MS")
        val path = "orders/$safeId"
        return try {
            requireUserId()
            db.collection("orders").document(safeId).update(
                mapOf(
                    "fulfillmentStage" to "delivered",
                    "trackingStatus" to "ອໍເດີ້ເຖິງປາຍທາງແລ້ວ",
                    "deliveredAt" to nowFormatted(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitOrderReview(orderId: String, review: OrderReview): Result<Unit> {
        val safeId = sanitizeId(orderId, "MS")
        val path = "orders/$safeId"
        return try {
            requireUserId()
            db.collection("orders").document(safeId).update(
                mapOf(
                    "review" to mapOf(
                        "rating" to review.rating.coerceIn(1, 5),
                        "comment" to review.comment.take(400),
                        "reviewedAt" to review.reviewedAt.ifBlank { nowFormatted() },
                        "reviewerName" to review.reviewerName.take(120)
                    ),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePendingOrder(orderId: String): Result<Unit> {
        val safeId = sanitizeId(orderId, "MS")
        val path = "orders/$safeId"
        return try {
            requireUserId()
            db.collection("orders").document(safeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateOrder(
        orderId: String,
        paymentStatus: String,
        paymentApprovalState: String,
        fulfillmentStage: String,
        trackingStatus: String,
        adminNote: String? = null
    ): Result<Unit> {
        val safeId = sanitizeId(orderId, "MS")
        val path = "orders/$safeId"
        return try {
            requireUserId()
            val updateMap = mutableMapOf<String, Any>(
                "paymentStatus" to paymentStatus,
                "paymentApprovalState" to paymentApprovalState,
                "fulfillmentStage" to fulfillmentStage,
                "trackingStatus" to trackingStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (paymentStatus == "ຈ່າຍແລ້ວ") {
                updateMap["paidAt"] = nowFormatted()
            }
            if (!adminNote.isNullOrBlank()) {
                updateMap["adminStatusNote"] = adminNote.take(400)
            }
            db.collection("orders").document(safeId).update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveBankSettings(settings: BankAccountSettings): Result<Unit> {
        val path = "settings/receiving_bank"
        return try {
            requireUserId()
            val cleanName = settings.accountName.trim().take(120)
            val cleanNumber = settings.accountNumber.replace(Regex("[^0-9]"), "").take(64)
            require(cleanName.length >= 2 && cleanNumber.length >= 6) {
                "Bank account name and valid account number are required."
            }
            val ref = db.collection("settings").document("receiving_bank")
            val snap = ref.get().await()
            val existingCreated = snap.getTimestamp("createdAt")
            val payload = mapOf(
                "bankId" to settings.bankId,
                "bankName" to settings.bankName.ifBlank { "BCEL One" }.take(120),
                "accountName" to cleanName,
                "accountNumber" to cleanNumber,
                "qrCodeImageUrl" to settings.qrCodeImageUrl.ifBlank { "local://img_default_qr" }.take(350000),
                "createdAt" to (existingCreated ?: FieldValue.serverTimestamp()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    @Suppress("UNCHECKED_CAST")
    private fun parseProfile(snap: DocumentSnapshot): CustomerProfile {
        val rawAddrs = (snap.get("addresses") as? List<Map<String, Any?>>).orEmpty()
        val addresses = rawAddrs.map { m ->
            SavedAddress(
                id = m["id"] as? String ?: "",
                label = m["label"] as? String ?: "",
                carrierId = m["carrierId"] as? String ?: "hal",
                province = m["province"] as? String ?: "",
                district = m["district"] as? String ?: "",
                branchName = m["branchName"] as? String ?: "",
                shippingBranch = m["shippingBranch"] as? String ?: ""
            )
        }
        val rawBanks = (snap.get("bankAccounts") as? List<Map<String, Any?>>).orEmpty()
        val banks = rawBanks.map { m ->
            SavedBankAccount(
                id = m["id"] as? String ?: "",
                bankId = m["bankId"] as? String ?: "bcel_one",
                bankName = m["bankName"] as? String ?: "BCEL One",
                accountName = m["accountName"] as? String ?: "",
                accountNumber = m["accountNumber"] as? String ?: "",
                createdAt = m["createdAt"] as? String ?: ""
            )
        }
        return CustomerProfile(
            customerId = snap.getString("customerId") ?: "",
            fullName = snap.getString("fullName") ?: "",
            phone = snap.getString("phone") ?: "",
            avatarUrl = snap.getString("avatarUrl"),
            otpVerified = snap.getBoolean("otpVerified") ?: true,
            termsAccepted = snap.getBoolean("termsAccepted") ?: true,
            registeredAt = snap.getString("registeredAt") ?: "",
            addresses = addresses,
            bankAccounts = banks
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseWorkspace(snap: DocumentSnapshot): CloudWorkspaceState {
        val rawCart = (snap.get("cart") as? List<Map<String, Any?>>).orEmpty()
        val cart = rawCart.mapNotNull { m ->
            val productId = m["productId"] as? String
            val nestedProd = m["product"] as? Map<String, Any?>
            val resolvedProduct = when {
                !productId.isNullOrBlank() -> {
                    CatalogData.DEFAULT_PRODUCTS.firstOrNull { it.id == productId } ?: Product(
                        id = productId,
                        sku = m["productSku"] as? String ?: productId,
                        name = m["productName"] as? String ?: "Product",
                        nameEn = m["productNameEn"] as? String ?: "Product",
                        category = m["productCategory"] as? String ?: "clothing",
                        price = (m["productPrice"] as? Number)?.toLong() ?: 0L,
                        image = m["productImage"] as? String ?: "prod_sky_tshirt",
                        variants = CatalogData.DEFAULT_VARIANTS,
                        sizes = CatalogData.defaultSizesFor(m["productCategory"] as? String ?: "clothing")
                    )
                }
                nestedProd != null -> {
                    val nid = nestedProd["id"] as? String ?: return@mapNotNull null
                    CatalogData.DEFAULT_PRODUCTS.firstOrNull { it.id == nid } ?: Product(
                        id = nid,
                        sku = nestedProd["sku"] as? String ?: nid,
                        name = nestedProd["name"] as? String ?: "Product",
                        nameEn = nestedProd["nameEn"] as? String ?: "Product",
                        category = nestedProd["category"] as? String ?: "clothing",
                        price = (nestedProd["price"] as? Number)?.toLong() ?: 0L,
                        image = nestedProd["image"] as? String ?: "prod_sky_tshirt",
                        variants = CatalogData.DEFAULT_VARIANTS
                    )
                }
                else -> return@mapNotNull null
            }
            val nestedVariant = m["variant"] as? Map<String, Any?>
            val variant = if (nestedVariant != null) {
                ProductVariant(
                    id = nestedVariant["id"] as? String ?: "sky-blue",
                    colorKey = nestedVariant["colorKey"] as? String ?: "sky",
                    label = nestedVariant["label"] as? String ?: "ສີຟ້າອ່ອນ",
                    colorHex = nestedVariant["colorHex"] as? String ?: "#38BDF8"
                )
            } else {
                ProductVariant(
                    id = m["variantId"] as? String ?: "sky-blue",
                    label = m["variantLabel"] as? String ?: "ສີຟ້າອ່ອນ",
                    colorHex = m["variantColorHex"] as? String ?: "#38BDF8"
                )
            }
            val nestedSize = m["selectedSize"] as? Map<String, Any?>
            val size = if (nestedSize != null) {
                ProductSize(
                    id = nestedSize["id"] as? String ?: "size-m",
                    label = nestedSize["label"] as? String ?: "M",
                    dimensionText = nestedSize["dimensionText"] as? String ?: "",
                    priceDelta = (nestedSize["priceDelta"] as? Number)?.toLong() ?: 0L,
                    scaleFactor = (nestedSize["scaleFactor"] as? Number)?.toDouble() ?: 1.0
                )
            } else {
                val sid = m["sizeId"] as? String
                if (!sid.isNullOrBlank()) {
                    ProductSize(
                        id = sid,
                        label = m["sizeLabel"] as? String ?: "M",
                        priceDelta = (m["sizePriceDelta"] as? Number)?.toLong() ?: 0L,
                        scaleFactor = (m["sizeScaleFactor"] as? Number)?.toDouble() ?: 1.0
                    )
                } else null
            }
            CartItem(
                product = resolvedProduct,
                variant = variant,
                selectedSize = size,
                quantity = ((m["quantity"] as? Number)?.toInt() ?: 1).coerceAtLeast(1)
            )
        }

        val rawNotifs = (snap.get("notifications") as? List<Map<String, Any?>>).orEmpty()
        val notifs = rawNotifs.mapIndexed { idx, m ->
            val titleVal = m["title"]
            val titleText = when (titleVal) {
                is String -> titleVal
                is Map<*, *> -> (titleVal["lo"] ?: titleVal["en"])?.toString() ?: "Mini Shop"
                else -> "Mini Shop"
            }
            val bodyVal = m["body"]
            val bodyText = when (bodyVal) {
                is String -> bodyVal
                is Map<*, *> -> (bodyVal["lo"] ?: bodyVal["en"])?.toString() ?: ""
                else -> ""
            }
            AppNotification(
                id = m["id"] as? String ?: "notif-$idx",
                title = titleText,
                body = bodyText,
                timeLabel = m["timeLabel"] as? String ?: "",
                read = m["read"] as? Boolean ?: false,
                createdAt = (m["createdAt"] as? Number)?.toLong() ?: 0L
            )
        }

        return CloudWorkspaceState(
            cart = cart,
            welcomeCouponClaimed = snap.getBoolean("welcomeCouponClaimed") ?: false,
            language = AppLanguage.fromCode(snap.getString("language")),
            notifications = notifs
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseOrder(snap: DocumentSnapshot): OrderRecord {
        val rawItems = (snap.get("items") as? List<Map<String, Any?>>).orEmpty()
        val items = rawItems.map { m ->
            OrderItem(
                productId = m["productId"] as? String ?: "",
                sku = m["sku"] as? String ?: "",
                name = m["name"] as? String ?: "",
                variant = m["variant"] as? String ?: "",
                quantity = (m["quantity"] as? Number)?.toInt() ?: 1,
                unitPrice = (m["unitPrice"] as? Number)?.toLong() ?: 0L,
                image = m["image"] as? String,
                storeId = m["storeId"] as? String,
                storeName = m["storeName"] as? String
            )
        }
        val rawReview = snap.get("review") as? Map<String, Any?>
        val review = rawReview?.let { r ->
            OrderReview(
                rating = (r["rating"] as? Number)?.toInt() ?: 5,
                comment = r["comment"] as? String ?: "",
                reviewedAt = r["reviewedAt"] as? String ?: "",
                reviewerName = r["reviewerName"] as? String ?: ""
            )
        }
        return OrderRecord(
            orderId = snap.getString("orderId") ?: snap.id,
            ownerUid = snap.getString("ownerUid") ?: "",
            customerId = snap.getString("customerId") ?: "",
            customerName = snap.getString("customerName") ?: "",
            customerPhone = snap.getString("customerPhone") ?: "",
            orderDate = snap.getString("orderDate") ?: "",
            orderTimestamp = (snap.get("orderTimestamp") as? Number)?.toLong() ?: 0L,
            carrierId = snap.getString("carrierId"),
            province = snap.getString("province") ?: "",
            district = snap.getString("district"),
            branchName = snap.getString("branchName"),
            shippingBranch = snap.getString("shippingBranch") ?: "",
            note = snap.getString("note"),
            itemsSummary = snap.getString("itemsSummary") ?: "",
            items = items,
            subtotal = (snap.get("subtotal") as? Number)?.toLong() ?: 0L,
            systemFee = (snap.get("systemFee") as? Number)?.toLong() ?: 0L,
            shippingFee = (snap.get("shippingFee") as? Number)?.toLong() ?: 0L,
            total = (snap.get("total") as? Number)?.toLong() ?: 0L,
            paymentMethod = snap.getString("paymentMethod") ?: "bcel_one",
            paymentMethodLabel = snap.getString("paymentMethodLabel") ?: "BCEL One",
            paymentAccountUsed = snap.getString("paymentAccountUsed") ?: "",
            paymentStatus = snap.getString("paymentStatus") ?: "ລໍຖ້າຊຳລະ",
            paymentApprovalState = snap.getString("paymentApprovalState") ?: "waiting",
            fulfillmentStage = snap.getString("fulfillmentStage") ?: "pending_payment",
            paidAt = snap.getString("paidAt"),
            deliveredAt = snap.getString("deliveredAt"),
            cancelledAt = snap.getString("cancelledAt"),
            adminStatusNote = snap.getString("adminStatusNote"),
            receiptVerifyCode = snap.getString("receiptVerifyCode"),
            paymentSlipUrl = snap.getString("paymentSlipUrl"),
            paymentSlipNote = snap.getString("paymentSlipNote"),
            review = review,
            trackingStatus = snap.getString("trackingStatus") ?: "ຮ້ານຄ້າຮັບອໍເດີ້ແລ້ວ",
            createdAt = snap.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = snap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseProduct(snap: DocumentSnapshot): Product? {
        val id = snap.getString("id") ?: snap.id
        val name = snap.getString("name") ?: return null
        val category = snap.getString("category") ?: "clothing"
        val rawVariants = (snap.get("variants") as? List<Map<String, Any?>>).orEmpty()
        val variants = if (rawVariants.isNotEmpty()) {
            rawVariants.map { v ->
                ProductVariant(
                    id = v["id"] as? String ?: "sky-blue",
                    colorKey = v["colorKey"] as? String ?: "sky",
                    label = v["label"] as? String ?: "ສີຟ້າອ່ອນ",
                    colorHex = v["colorHex"] as? String ?: "#38BDF8"
                )
            }
        } else CatalogData.DEFAULT_VARIANTS

        val rawSizes = (snap.get("sizes") as? List<Map<String, Any?>>).orEmpty()
        val sizes = if (rawSizes.isNotEmpty()) {
            rawSizes.map { s ->
                ProductSize(
                    id = s["id"] as? String ?: "size-m",
                    label = s["label"] as? String ?: "M",
                    dimensionText = s["dimensionText"] as? String ?: "",
                    priceDelta = (s["priceDelta"] as? Number)?.toLong() ?: 0L,
                    scaleFactor = (s["scaleFactor"] as? Number)?.toDouble() ?: 1.0
                )
            }
        } else CatalogData.defaultSizesFor(category)

        return Product(
            id = id,
            sku = snap.getString("sku") ?: id,
            name = name,
            nameEn = snap.getString("nameEn") ?: name,
            nameTh = snap.getString("nameTh") ?: name,
            nameZh = snap.getString("nameZh") ?: name,
            category = category,
            categoryLabel = snap.getString("categoryLabel") ?: "",
            price = (snap.get("price") as? Number)?.toLong() ?: 0L,
            originalPrice = (snap.get("originalPrice") as? Number)?.toLong(),
            discountPercent = (snap.get("discountPercent") as? Number)?.toInt(),
            buyOneGetOne = snap.getBoolean("isBuyOneGetOne") ?: false,
            soldCount = (snap.get("soldCount") as? Number)?.toInt() ?: 120,
            collectionTags = (snap.get("collectionTags") as? List<String>).orEmpty(),
            stock = (snap.get("stock") as? Number)?.toInt() ?: 20,
            promotion = snap.getString("promotion") ?: "",
            image = snap.getString("image") ?: "prod_sky_tshirt",
            storeId = snap.getString("storeId"),
            description = snap.getString("description") ?: "",
            specs = snap.getString("specs") ?: "",
            variants = variants,
            sizes = sizes
        )
    }
}

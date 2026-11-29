package com.minishop.app.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import com.minishop.app.data.CatalogData
import com.minishop.app.data.ProductScanRepository
import com.minishop.app.data.ShopRepository
import com.minishop.app.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "ShopViewModel"
private const val STOP_TIMEOUT_MS = 5000L

class ShopViewModel(
    private val repository: ShopRepository,
    private val scanRepository: ProductScanRepository,
    private val currentUserId: String,
    private val userDisplayName: String,
    private val userPhotoUrl: String?,
    val isAdmin: Boolean
) : ViewModel() {

    private val _selectedCategory = MutableStateFlow(ProductCategory.ALL)
    val selectedCategory: StateFlow<ProductCategory> = _selectedCategory.asStateFlow()

    private val _selectedCollection = MutableStateFlow(CollectionFilter.ALL)
    val selectedCollection: StateFlow<CollectionFilter> = _selectedCollection.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _currency = MutableStateFlow(AppCurrency.LAK)
    val currency: StateFlow<AppCurrency> = _currency.asStateFlow()

    private val _selectedCartKeys = MutableStateFlow<Set<String>>(emptySet())
    val selectedCartKeys: StateFlow<Set<String>> = _selectedCartKeys.asStateFlow()

    private val _scanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _localProfile = MutableStateFlow(
        CustomerProfile(
            customerId = "CUS-${currentUserId.take(8)}",
            fullName = userDisplayName.ifBlank { "Mini Shop Member" },
            phone = "0200000000",
            avatarUrl = userPhotoUrl
        )
    )

    private val _localWorkspace = MutableStateFlow(CloudWorkspaceState())

    val profileState: StateFlow<CustomerProfile> = repository.observeProfile(currentUserId)
        .filterNotNull()
        .onEach { _localProfile.value = it }
        .catch { error ->
            handleStreamError("observeProfile", error)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), _localProfile.value)

    val workspaceState: StateFlow<CloudWorkspaceState> = repository.observeWorkspace(currentUserId)
        .onEach { ws ->
            _localWorkspace.value = ws
            val currentKeys = ws.cart.map { it.itemKey }.toSet()
            _selectedCartKeys.update { existing ->
                val valid = existing.intersect(currentKeys)
                if (valid.isEmpty() && currentKeys.isNotEmpty()) currentKeys else valid
            }
        }
        .catch { error ->
            handleStreamError("observeWorkspace", error)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), _localWorkspace.value)

    val ordersState: StateFlow<UiState<List<OrderRecord>>> = repository.observeOrders(currentUserId, isAdmin)
        .map<List<OrderRecord>, UiState<List<OrderRecord>>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapOrRethrow(error)
            Log.w(TAG, "Error observing orders", root)
            emit(UiState.Error(root.message ?: "Failed to load orders"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val products: StateFlow<List<Product>> = repository.observeProducts()
        .map { remote ->
            if (remote.isEmpty()) CatalogData.DEFAULT_PRODUCTS
            else {
                val remoteById = remote.associateBy { it.id }
                val mergedDefaults = CatalogData.DEFAULT_PRODUCTS.map { remoteById[it.id] ?: it }
                val extras = remote.filter { p -> CatalogData.DEFAULT_PRODUCTS.none { it.id == p.id } }
                extras + mergedDefaults
            }
        }
        .catch { error ->
            handleStreamError("observeProducts", error)
            emit(CatalogData.DEFAULT_PRODUCTS)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CatalogData.DEFAULT_PRODUCTS)

    val bankSettings: StateFlow<BankAccountSettings> = repository.observeBankSettings()
        .map { it ?: BankAccountSettings() }
        .catch { error ->
            handleStreamError("observeBankSettings", error)
            emit(BankAccountSettings())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), BankAccountSettings())

    val filteredProducts: StateFlow<List<Product>> = combine(
        products,
        selectedCategory,
        selectedCollection,
        searchQuery
    ) { all, cat, col, query ->
        val q = query.trim().lowercase()
        all.filter { p ->
            val catMatch = cat == ProductCategory.ALL || p.category == cat.id
            val colMatch = col == CollectionFilter.ALL || p.collectionTags.contains(col.id)
            val searchMatch = q.isEmpty() ||
                p.name.lowercase().contains(q) ||
                p.nameEn.lowercase().contains(q) ||
                p.nameTh.lowercase().contains(q) ||
                p.sku.lowercase().contains(q) ||
                p.categoryLabel.lowercase().contains(q)
            catMatch && colMatch && searchMatch
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CatalogData.DEFAULT_PRODUCTS)

    init {
        viewModelScope.launch {
            val result = repository.ensureUserInitialized(userDisplayName, userPhotoUrl)
            if (result.isFailure) {
                _snackbarMessage.value = result.exceptionOrNull()?.localizedMessage
            }
        }
    }

    fun selectCategory(category: ProductCategory) {
        _selectedCategory.value = category
    }

    fun selectCollection(collection: CollectionFilter) {
        _selectedCollection.value = collection
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setCurrency(currency: AppCurrency) {
        _currency.value = currency
    }

    fun setLanguage(language: AppLanguage) {
        val next = _localWorkspace.value.copy(language = language)
        persistWorkspace(next)
    }

    fun claimWelcomeCoupon() {
        if (_localWorkspace.value.welcomeCouponClaimed) return
        val next = _localWorkspace.value.copy(
            welcomeCouponClaimed = true,
            notifications = listOf(
                AppNotification(
                    id = "notif-${System.currentTimeMillis()}",
                    title = "Welcome Coupon 15%",
                    body = "15% member discount coupon activated in your cart.",
                    timeLabel = nowTime(),
                    read = false,
                    createdAt = System.currentTimeMillis()
                )
            ) + _localWorkspace.value.notifications
        )
        persistWorkspace(next)
        _snackbarMessage.value = "15% welcome coupon activated!"
    }

    fun addToCart(product: Product, variant: ProductVariant, size: ProductSize?, qty: Int = 1) {
        val current = _localWorkspace.value.cart.toMutableList()
        val key = "${product.id}__${variant.id}__${size?.id ?: "std"}"
        val idx = current.indexOfFirst { it.itemKey == key }
        if (idx >= 0) {
            val existing = current[idx]
            current[idx] = existing.copy(quantity = existing.quantity + qty)
        } else {
            current.add(0, CartItem(product, variant, size, qty.coerceAtLeast(1)))
        }
        _selectedCartKeys.update { it + key }
        persistWorkspace(_localWorkspace.value.copy(cart = current))
        _snackbarMessage.value = "${product.localizedName(_localWorkspace.value.language)} +$qty"
    }

    fun updateCartQuantity(itemKey: String, delta: Int) {
        val current = _localWorkspace.value.cart.toMutableList()
        val idx = current.indexOfFirst { it.itemKey == itemKey }
        if (idx < 0) return
        val nextQty = current[idx].quantity + delta
        if (nextQty <= 0) {
            current.removeAt(idx)
            _selectedCartKeys.update { it - itemKey }
        } else {
            current[idx] = current[idx].copy(quantity = nextQty)
        }
        persistWorkspace(_localWorkspace.value.copy(cart = current))
    }

    fun removeCartItem(itemKey: String) {
        val nextCart = _localWorkspace.value.cart.filterNot { it.itemKey == itemKey }
        _selectedCartKeys.update { it - itemKey }
        persistWorkspace(_localWorkspace.value.copy(cart = nextCart))
    }

    fun toggleCartSelection(itemKey: String) {
        _selectedCartKeys.update { set ->
            if (set.contains(itemKey)) set - itemKey else set + itemKey
        }
    }

    fun saveProfileDetails(fullName: String, phone: String) {
        val updated = _localProfile.value.copy(
            fullName = fullName.trim().ifBlank { _localProfile.value.fullName },
            phone = phone.trim().ifBlank { _localProfile.value.phone }
        )
        persistProfile(updated)
    }

    fun addAddress(address: SavedAddress) {
        val next = (listOf(address) + _localProfile.value.addresses).take(3)
        persistProfile(_localProfile.value.copy(addresses = next))
    }

    fun removeAddress(addressId: String) {
        val next = _localProfile.value.addresses.filterNot { it.id == addressId }
        persistProfile(_localProfile.value.copy(addresses = next))
    }

    fun saveLinkedBank(bank: SavedBankAccount) {
        persistProfile(_localProfile.value.copy(bankAccounts = listOf(bank)))
    }

    fun placeOrder(
        selectedItems: List<CartItem>,
        address: SavedAddress,
        paymentMethod: PaymentMethod,
        slipDataUrl: String?,
        slipNote: String?,
        orderNote: String?,
        onSuccess: (OrderRecord) -> Unit
    ) {
        if (selectedItems.isEmpty()) return
        val ws = _localWorkspace.value
        val profile = _localProfile.value
        val discountRate = if (ws.welcomeCouponClaimed) 0.15 else 0.0
        val totals = CatalogData.calculateCheckoutTotals(selectedItems, discountRate)
        val nowMs = System.currentTimeMillis()
        val orderId = "MS-${SimpleDateFormat("yyMMddHHmmss", Locale.US).format(Date(nowMs))}"
        val summary = selectedItems.joinToString(", ") {
            "${it.product.name} (${it.variant.label}${it.selectedSize?.let { s -> " / ${s.label}" } ?: ""}) x${it.quantity}"
        }
        val orderItems = selectedItems.map { ci ->
            val storeMeta = CatalogData.getProductStoreMeta(ci.product, ws.language)
            OrderItem(
                productId = ci.product.id,
                sku = ci.product.sku,
                name = ci.product.name,
                variant = listOfNotNull(ci.variant.label, ci.selectedSize?.label).joinToString(" · "),
                quantity = ci.quantity,
                unitPrice = ci.unitPrice,
                image = ci.product.image,
                storeId = storeMeta.store.id,
                storeName = storeMeta.store.name
            )
        }
        val bank = bankSettings.value
        val order = OrderRecord(
            orderId = orderId,
            ownerUid = currentUserId,
            customerId = profile.customerId.ifBlank { "CUS-${currentUserId.take(8)}" },
            customerName = profile.fullName.ifBlank { userDisplayName.ifBlank { "Mini Shop Member" } },
            customerPhone = profile.phone.ifBlank { "0200000000" },
            orderDate = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date(nowMs)),
            orderTimestamp = nowMs,
            carrierId = address.carrierId,
            province = address.province,
            district = address.district,
            branchName = address.branchName,
            shippingBranch = address.shippingBranch.ifBlank { "${address.carrierId.uppercase()} - ${address.branchName}" },
            note = orderNote?.takeIf { it.isNotBlank() },
            itemsSummary = summary,
            items = orderItems,
            subtotal = totals.discountedSubtotal,
            systemFee = totals.systemFee,
            shippingFee = totals.shippingFee,
            total = totals.total,
            paymentMethod = paymentMethod.id,
            paymentMethodLabel = paymentMethod.shortName,
            paymentAccountUsed = "${bank.bankName} · ${bank.accountName} (${bank.accountNumber})",
            paymentStatus = "ລໍຖ້າຊຳລະ",
            paymentApprovalState = "waiting",
            fulfillmentStage = "pending_payment",
            paymentSlipUrl = slipDataUrl,
            paymentSlipNote = slipNote?.takeIf { it.isNotBlank() },
            trackingStatus = "ຮ້ານຄ້າຮັບອໍເດີ້ແລ້ວ"
        )

        viewModelScope.launch {
            val res = repository.createOrder(order)
            if (res.isSuccess) {
                val purchasedKeys = selectedItems.map { it.itemKey }.toSet()
                val remainingCart = _localWorkspace.value.cart.filterNot { purchasedKeys.contains(it.itemKey) }
                val newNotif = AppNotification(
                    id = "notif-$nowMs",
                    title = "Order $orderId Created",
                    body = "Total ${CatalogData.formatPrice(totals.total, _currency.value)} · Waiting for verification",
                    timeLabel = nowTime(),
                    read = false,
                    createdAt = nowMs
                )
                persistWorkspace(
                    _localWorkspace.value.copy(
                        cart = remainingCart,
                        notifications = listOf(newNotif) + _localWorkspace.value.notifications
                    )
                )
                _selectedCartKeys.value = remainingCart.map { it.itemKey }.toSet()
                _snackbarMessage.value = "Order $orderId submitted!"
                onSuccess(res.getOrThrow())
            } else {
                _snackbarMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to create order"
            }
        }
    }

    fun attachOrderSlip(orderId: String, slipDataUrl: String, note: String) {
        viewModelScope.launch {
            val res = repository.attachPaymentSlip(orderId, slipDataUrl, note)
            _snackbarMessage.value = if (res.isSuccess) "Payment slip attached!" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun confirmDelivery(orderId: String) {
        viewModelScope.launch {
            val res = repository.confirmDeliveryReceived(orderId)
            _snackbarMessage.value = if (res.isSuccess) "Delivery confirmed!" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun submitReview(orderId: String, rating: Int, comment: String) {
        viewModelScope.launch {
            val review = OrderReview(
                rating = rating,
                comment = comment.trim(),
                reviewedAt = nowTime(),
                reviewerName = _localProfile.value.fullName.ifBlank { userDisplayName }
            )
            val res = repository.submitOrderReview(orderId, review)
            _snackbarMessage.value = if (res.isSuccess) "Thank you for your review!" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun cancelPendingOrder(orderId: String) {
        viewModelScope.launch {
            val res = repository.deletePendingOrder(orderId)
            _snackbarMessage.value = if (res.isSuccess) "Order cancelled" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun adminApproveOrder(orderId: String) {
        viewModelScope.launch {
            val res = repository.adminUpdateOrder(
                orderId = orderId,
                paymentStatus = "ຈ່າຍແລ້ວ",
                paymentApprovalState = "approved",
                fulfillmentStage = "packing",
                trackingStatus = "ກຳລັງກຽມອໍເດີ້"
            )
            _snackbarMessage.value = if (res.isSuccess) "Order $orderId approved & moved to Packing" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun adminRejectOrder(orderId: String) {
        viewModelScope.launch {
            val res = repository.adminUpdateOrder(
                orderId = orderId,
                paymentStatus = "ລໍຖ້າຊຳລະ",
                paymentApprovalState = "rejected",
                fulfillmentStage = "pending_payment",
                trackingStatus = "ຮ້ານຄ້າຮັບອໍເດີ້ແລ້ວ",
                adminNote = "Please re-upload a clear payment slip"
            )
            _snackbarMessage.value = if (res.isSuccess) "Slip rejected for $orderId" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun adminAdvanceOrder(order: OrderRecord) {
        val (nextStage, nextTrack) = when (order.fulfillmentStage) {
            "paid", "packing" -> "shipping" to "ກຳລັງຢູ່ໃນການຈັດສົ່ງ"
            "shipping" -> "delivered" to "ອໍເດີ້ເຖິງປາຍທາງແລ້ວ"
            else -> return
        }
        viewModelScope.launch {
            val res = repository.adminUpdateOrder(
                orderId = order.orderId,
                paymentStatus = "ຈ່າຍແລ້ວ",
                paymentApprovalState = "approved",
                fulfillmentStage = nextStage,
                trackingStatus = nextTrack
            )
            _snackbarMessage.value = if (res.isSuccess) "Updated ${order.orderId} -> $nextStage" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun adminSaveBankSettings(settings: BankAccountSettings) {
        viewModelScope.launch {
            val res = repository.saveBankSettings(settings)
            _snackbarMessage.value = if (res.isSuccess) "Receiving bank settings saved!" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun scanProductImage(bitmap: Bitmap) {
        viewModelScope.launch {
            _scanState.value = ScanUiState.Loading
            val res = scanRepository.scanProductPhoto(
                bitmap = bitmap,
                catalog = products.value,
                language = _localWorkspace.value.language
            )
            _scanState.value = res
        }
    }

    fun resetScanState() {
        _scanState.value = ScanUiState.Idle
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    private fun persistProfile(profile: CustomerProfile) {
        _localProfile.value = profile
        viewModelScope.launch {
            val res = repository.updateProfile(profile)
            if (res.isFailure) {
                _snackbarMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save profile"
            } else {
                _snackbarMessage.value = "Profile saved"
            }
        }
    }

    private fun persistWorkspace(state: CloudWorkspaceState) {
        _localWorkspace.value = state
        viewModelScope.launch {
            val res = repository.saveWorkspaceState(state)
            if (res.isFailure) {
                _snackbarMessage.value = res.exceptionOrNull()?.localizedMessage
            }
        }
    }

    private fun unwrapOrRethrow(error: Throwable): Throwable {
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        return fsErr ?: error
    }

    private fun handleStreamError(label: String, error: Throwable) {
        val root = unwrapOrRethrow(error)
        Log.w(TAG, "Stream $label error", root)
    }

    private fun nowTime(): String =
        SimpleDateFormat("HH:mm", Locale.US).format(Date())
}

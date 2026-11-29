package com.minishop.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.minishop.app.data.CatalogData
import com.minishop.app.data.ShopStrings
import com.minishop.app.model.*
import com.minishop.app.ui.components.*
import com.minishop.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CartCheckoutScreen(
    cart: List<CartItem>,
    selectedKeys: Set<String>,
    welcomeCouponClaimed: Boolean,
    ordersState: UiState<List<OrderRecord>>,
    addresses: List<SavedAddress>,
    bankSettings: BankAccountSettings,
    language: AppLanguage,
    currency: AppCurrency,
    strings: ShopStrings,
    onToggleSelect: (String) -> Unit,
    onUpdateQty: (String, Int) -> Unit,
    onRemoveItem: (String) -> Unit,
    onAddAddress: (SavedAddress) -> Unit,
    onPlaceOrder: (List<CartItem>, SavedAddress, PaymentMethod, String?, String?, String?, () -> Unit) -> Unit,
    onAttachSlipToOrder: (String, String, String) -> Unit,
    onConfirmDelivery: (String) -> Unit,
    onSubmitReview: (String, Int, String) -> Unit,
    onCancelPendingOrder: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(CartHubTab.CART) }
    var showCheckoutSheet by remember { mutableStateOf(false) }
    var reviewingOrderId by remember { mutableStateOf<String?>(null) }
    var slipTargetOrderId by remember { mutableStateOf<String?>(null) }

    val orderSlipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val orderId = slipTargetOrderId
        if (uri != null && orderId != null) {
            scope.launch {
                val dataUrl = withContext(Dispatchers.IO) {
                    compressUriToDataUrl(context.contentResolver, uri)
                }
                if (dataUrl != null) {
                    onAttachSlipToOrder(orderId, dataUrl, "Uploaded via Android app")
                }
            }
        }
    }

    val selectedItems = remember(cart, selectedKeys) {
        cart.filter { selectedKeys.contains(it.itemKey) }
    }
    val totals = remember(selectedItems, welcomeCouponClaimed) {
        CatalogData.calculateCheckoutTotals(selectedItems, if (welcomeCouponClaimed) 0.15 else 0.0)
    }

    val allOrders = (ordersState as? UiState.Success)?.data.orEmpty()
    val paymentOrders = remember(allOrders) { allOrders.filter { it.fulfillmentStage == "pending_payment" } }
    val packingOrders = remember(allOrders) { allOrders.filter { it.fulfillmentStage == "paid" || it.fulfillmentStage == "packing" } }
    val shippingOrders = remember(allOrders) { allOrders.filter { it.fulfillmentStage == "shipping" } }
    val historyOrders = remember(allOrders) { allOrders.filter { it.fulfillmentStage == "delivered" || it.fulfillmentStage == "cancelled" } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 5-Tab Cart & Order Tracking Hub Header
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
            ScrollableTabRow(
                selectedTabIndex = activeTab.ordinal,
                edgePadding = 12.dp,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                val tabs = listOf(
                    CartHubTab.CART to "${strings.tabCart} (${cart.size})",
                    CartHubTab.PAYMENT to "${strings.tabPayment} (${paymentOrders.size})",
                    CartHubTab.PACKING to "${strings.tabPacking} (${packingOrders.size})",
                    CartHubTab.SHIPPING to "${strings.tabShipping} (${shippingOrders.size})",
                    CartHubTab.HISTORY to "${strings.tabHistory} (${historyOrders.size})"
                )
                tabs.forEach { (tab, label) ->
                    Tab(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        text = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge) },
                        modifier = Modifier.testTag("cart_hub_tab_${tab.id}")
                    )
                }
            }
        }

        when (activeTab) {
            CartHubTab.CART -> {
                if (cart.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Rounded.ShoppingBag,
                        title = strings.emptyCartTitle,
                        subtitle = strings.emptyCartDesc
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(cart, key = { it.itemKey }) { item ->
                            CartItemCard(
                                item = item,
                                isSelected = selectedKeys.contains(item.itemKey),
                                language = language,
                                currency = currency,
                                onToggleSelect = { onToggleSelect(item.itemKey) },
                                onMinus = { onUpdateQty(item.itemKey, -1) },
                                onPlus = { onUpdateQty(item.itemKey, 1) },
                                onRemove = { onRemoveItem(item.itemKey) }
                            )
                        }

                        // Totals Summary Card
                        item {
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SummaryRow(strings.subtotal, CatalogData.formatPrice(totals.subtotal, currency))
                                    if (totals.discountAmount > 0) {
                                        SummaryRow(
                                            strings.welcomeDiscount,
                                            "-${CatalogData.formatPrice(totals.discountAmount, currency)}",
                                            valueColor = VerifiedEmerald
                                        )
                                    }
                                    SummaryRow(strings.systemFee, CatalogData.formatPrice(totals.systemFee, currency))
                                    SummaryRow(strings.shippingFee, CatalogData.formatPrice(totals.shippingFee, currency))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = strings.grandTotal,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = CatalogData.formatPrice(totals.total, currency),
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Button(
                                        onClick = { showCheckoutSheet = true },
                                        enabled = selectedItems.isNotEmpty(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp)
                                            .height(52.dp)
                                            .testTag("open_checkout_sheet_button"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text(strings.checkoutBtn, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                val listForTab = when (activeTab) {
                    CartHubTab.PAYMENT -> paymentOrders
                    CartHubTab.PACKING -> packingOrders
                    CartHubTab.SHIPPING -> shippingOrders
                    else -> historyOrders
                }
                if (ordersState is UiState.Loading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (listForTab.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Rounded.LocalShipping,
                        title = strings.noOrdersYet,
                        subtitle = ""
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(listForTab, key = { it.orderId }) { order ->
                            OrderTrackingCard(
                                order = order,
                                currency = currency,
                                strings = strings,
                                onAttachSlip = {
                                    slipTargetOrderId = order.orderId
                                    orderSlipPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onConfirmDelivery = { onConfirmDelivery(order.orderId) },
                                onWriteReview = { reviewingOrderId = order.orderId },
                                onCancelOrder = { onCancelPendingOrder(order.orderId) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCheckoutSheet) {
        CheckoutSheet(
            selectedItems = selectedItems,
            totals = totals,
            addresses = addresses,
            bankSettings = bankSettings,
            language = language,
            currency = currency,
            strings = strings,
            onAddAddress = onAddAddress,
            onDismiss = { showCheckoutSheet = false },
            onConfirmOrder = { addr, bank, slip, slipNote, orderNote ->
                onPlaceOrder(selectedItems, addr, bank, slip, slipNote, orderNote) {
                    showCheckoutSheet = false
                    activeTab = CartHubTab.PAYMENT
                }
            }
        )
    }

    if (reviewingOrderId != null) {
        ReviewOrderDialog(
            strings = strings,
            onDismiss = { reviewingOrderId = null },
            onSubmit = { rating, comment ->
                onSubmitReview(reviewingOrderId!!, rating, comment)
                reviewingOrderId = null
            }
        )
    }
}

@Composable
private fun CartItemCard(
    item: CartItem,
    isSelected: Boolean,
    language: AppLanguage,
    currency: AppCurrency,
    onToggleSelect: () -> Unit,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onRemove: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelect() },
                modifier = Modifier.testTag("cart_select_${item.itemKey}")
            )
            ProductImage(
                imagePath = item.product.image,
                contentDescription = item.product.localizedName(language),
                tintHex = item.variant.colorHex,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = item.product.localizedName(language),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOfNotNull(item.variant.label, item.selectedSize?.label).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = CatalogData.formatPrice(item.unitPrice, currency),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onMinus, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = "Minus", modifier = Modifier.size(20.dp))
                        }
                        Text(
                            text = "${item.quantity}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily)
                        )
                        IconButton(onClick = onPlus, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.AddCircleOutline, contentDescription = "Plus", modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = PromoRed, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderTrackingCard(
    order: OrderRecord,
    currency: AppCurrency,
    strings: ShopStrings,
    onAttachSlip: () -> Unit,
    onConfirmDelivery: () -> Unit,
    onWriteReview: () -> Unit,
    onCancelOrder: () -> Unit
) {
    val stageColor = when (order.fulfillmentStage) {
        "delivered" -> VerifiedEmerald
        "shipping" -> SkyPrimary
        "packing", "paid" -> WarningAmber
        "cancelled" -> PromoRed
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("order_card_${order.orderId}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = order.orderId,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = order.orderDate,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = order.trackingStatus,
                    containerColor = stageColor.copy(alpha = 0.14f),
                    contentColor = stageColor
                )
            }

            Text(
                text = order.itemsSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${order.province} · ${order.shippingBranch}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = CatalogData.formatPrice(order.total, currency),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (!order.paymentSlipUrl.isNullOrBlank()) {
                StatusPill(
                    label = "${strings.slipAttached} (${order.paymentApprovalState})",
                    containerColor = VerifiedEmeraldContainer,
                    contentColor = VerifiedEmerald
                )
            }

            if (!order.adminStatusNote.isNullOrBlank()) {
                Text(
                    text = "Admin: ${order.adminStatusNote}",
                    style = MaterialTheme.typography.labelSmall,
                    color = PromoRed
                )
            }

            // Stage-specific actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (order.fulfillmentStage == "pending_payment") {
                    OutlinedButton(
                        onClick = onAttachSlip,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.attachSlipBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onCancelOrder,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PromoRed)
                    ) {
                        Text(strings.deleteOrderBtn)
                    }
                } else if (order.fulfillmentStage == "shipping") {
                    Button(
                        onClick = onConfirmDelivery,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Inventory, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.confirmDeliveredBtn)
                    }
                } else if (order.fulfillmentStage == "delivered" && order.review == null) {
                    OutlinedButton(
                        onClick = onWriteReview,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.RateReview, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.writeReviewBtn)
                    }
                } else if (order.review != null) {
                    Text(
                        text = "${"★".repeat(order.review.rating)} ${order.review.comment}",
                        style = MaterialTheme.typography.labelMedium,
                        color = WarningAmber
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
            color = valueColor
        )
    }
}

@Composable
private fun EmptyStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                modifier = Modifier.size(52.dp)
            )
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

package com.minishop.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.minishop.app.data.CatalogData
import com.minishop.app.data.ShopStrings
import com.minishop.app.model.*
import com.minishop.app.ui.components.ProductImage
import com.minishop.app.ui.components.StatusPill
import com.minishop.app.ui.theme.*

@Composable
fun AdminScreen(
    ordersState: UiState<List<OrderRecord>>,
    bankSettings: BankAccountSettings,
    currency: AppCurrency,
    strings: ShopStrings,
    onApproveOrder: (String) -> Unit,
    onRejectOrder: (String) -> Unit,
    onAdvanceOrder: (OrderRecord) -> Unit,
    onSaveBankSettings: (BankAccountSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val orders = (ordersState as? UiState.Success)?.data.orEmpty()
    var bankName by remember(bankSettings) { mutableStateOf(bankSettings.bankName) }
    var accountName by remember(bankSettings) { mutableStateOf(bankSettings.accountName) }
    var accountNumber by remember(bankSettings) { mutableStateOf(bankSettings.accountNumber) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = SkyPrimaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.AdminPanelSettings,
                            contentDescription = null,
                            tint = SkyPrimary
                        )
                    }
                }
                Column {
                    Text(
                        text = strings.adminTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${orders.size} total orders synced in Firestore",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Receiving Bank Settings Editor
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Receiving LAO QR Bank Account",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    OutlinedTextField(
                        value = bankName,
                        onValueChange = { bankName = it },
                        label = { Text("Bank Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = accountName,
                        onValueChange = { accountName = it },
                        label = { Text("Account Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = accountNumber,
                        onValueChange = { accountNumber = it },
                        label = { Text("Account Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onSaveBankSettings(
                                bankSettings.copy(
                                    bankName = bankName.trim(),
                                    accountName = accountName.trim(),
                                    accountNumber = accountNumber.trim()
                                )
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_save_bank_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.saveSettings)
                    }
                }
            }
        }

        // All Customer Orders for Verification & Fulfillment
        items(orders, key = { it.orderId }) { order ->
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_order_${order.orderId}")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = order.orderId,
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "${order.customerName} · ${order.customerPhone}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            label = order.fulfillmentStage.uppercase(),
                            containerColor = SkyPrimaryContainer,
                            contentColor = SkyOnPrimaryContainer
                        )
                    }

                    Text(order.itemsSummary, style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "${order.province} · ${order.shippingBranch} · ${CatalogData.formatPrice(order.total, currency)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.primary
                    )

                    if (!order.paymentSlipUrl.isNullOrBlank()) {
                        ProductImage(
                            imagePath = order.paymentSlipUrl,
                            contentDescription = "Payment slip for ${order.orderId}",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (order.fulfillmentStage == "pending_payment") {
                            Button(
                                onClick = { onApproveOrder(order.orderId) },
                                colors = ButtonDefaults.buttonColors(containerColor = VerifiedEmerald),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_approve_${order.orderId}")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.approvePayment, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onRejectOrder(order.orderId) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PromoRed),
                                modifier = Modifier.testTag("admin_reject_${order.orderId}")
                            ) {
                                Text(strings.rejectPayment)
                            }
                        } else if (order.fulfillmentStage == "paid" || order.fulfillmentStage == "packing" || order.fulfillmentStage == "shipping") {
                            Button(
                                onClick = { onAdvanceOrder(order) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_advance_${order.orderId}")
                            ) {
                                Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.advanceStage)
                            }
                        }
                    }
                }
            }
        }
    }
}

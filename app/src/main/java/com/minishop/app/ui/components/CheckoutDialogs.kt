package com.minishop.app.ui.components

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.minishop.app.data.CatalogData
import com.minishop.app.data.ShopStrings
import com.minishop.app.model.*
import com.minishop.app.ui.theme.MonoFontFamily
import com.minishop.app.ui.theme.SkyPrimaryContainer
import com.minishop.app.ui.theme.SkyOnPrimaryContainer
import com.minishop.app.ui.theme.VerifiedEmerald
import com.minishop.app.ui.theme.VerifiedEmeraldContainer
import com.minishop.app.ui.theme.WarningAmber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

fun compressUriToDataUrl(resolver: ContentResolver, uri: Uri, maxDim: Int = 800, quality: Int = 72): String? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
    var sample = 1
    while (opts.outWidth / sample > maxDim * 2 || opts.outHeight / sample > maxDim * 2) {
        sample *= 2
    }
    val raw = resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val scale = minOf(maxDim.toFloat() / raw.width, maxDim.toFloat() / raw.height, 1f)
    val scaled = if (scale < 1f) {
        Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt().coerceAtLeast(1), (raw.height * scale).toInt().coerceAtLeast(1), true)
    } else raw
    val baos = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
    val bytes = baos.toByteArray()
    return "data:image/jpeg;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAddressDialog(
    language: AppLanguage,
    strings: ShopStrings,
    onDismiss: () -> Unit,
    onSave: (SavedAddress) -> Unit
) {
    val provinces = remember { CatalogData.LAO_PROVINCES.keys.toList() }
    var selectedCarrierId by remember { mutableStateOf("hal") }
    var selectedProvince by remember { mutableStateOf(provinces.first()) }
    val districts = remember(selectedProvince) { CatalogData.LAO_PROVINCES[selectedProvince].orEmpty() }
    var selectedDistrict by remember(selectedProvince) { mutableStateOf(districts.firstOrNull().orEmpty()) }
    var branchName by remember { mutableStateOf("") }
    var provinceMenuExpanded by remember { mutableStateOf(false) }
    var districtMenuExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addAddressBtn, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(strings.carrierLabel, style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CatalogData.SHIPPING_CARRIERS.forEach { carrier ->
                        val selected = carrier.id == selectedCarrierId
                        Surface(
                            onClick = { selectedCarrierId = carrier.id },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) SkyPrimaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("carrier_option_${carrier.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Image(
                                    painter = painterResource(CatalogData.carrierDrawableRes(carrier.id)),
                                    contentDescription = carrier.id,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                )
                                Text(
                                    text = carrier.id.uppercase(),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) SkyOnPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Province dropdown
                ExposedDropdownMenuBox(
                    expanded = provinceMenuExpanded,
                    onExpandedChange = { provinceMenuExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedProvince,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(strings.provinceLabel) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = provinceMenuExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = provinceMenuExpanded,
                        onDismissRequest = { provinceMenuExpanded = false }
                    ) {
                        provinces.forEach { prov ->
                            DropdownMenuItem(
                                text = { Text(prov) },
                                onClick = {
                                    selectedProvince = prov
                                    provinceMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                // District dropdown
                ExposedDropdownMenuBox(
                    expanded = districtMenuExpanded,
                    onExpandedChange = { districtMenuExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedDistrict,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(strings.districtLabel) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = districtMenuExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = districtMenuExpanded,
                        onDismissRequest = { districtMenuExpanded = false }
                    ) {
                        districts.forEach { dist ->
                            DropdownMenuItem(
                                text = { Text(dist) },
                                onClick = {
                                    selectedDistrict = dist
                                    districtMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = branchName,
                    onValueChange = { branchName = it },
                    label = { Text(strings.branchLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("address_branch_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val branch = branchName.trim().ifBlank { selectedDistrict.ifBlank { selectedProvince } }
                    val carrierLabel = CatalogData.SHIPPING_CARRIERS.firstOrNull { it.id == selectedCarrierId }?.labels?.get(language)
                        ?: selectedCarrierId.uppercase()
                    onSave(
                        SavedAddress(
                            id = "addr-${System.currentTimeMillis()}",
                            label = "$selectedProvince · $branch",
                            carrierId = selectedCarrierId,
                            province = selectedProvince,
                            district = selectedDistrict,
                            branchName = branch,
                            shippingBranch = "$carrierLabel - $branch"
                        )
                    )
                },
                modifier = Modifier.testTag("save_address_confirm_button")
            ) {
                Text(strings.saveBtn)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelBtn) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckoutSheet(
    selectedItems: List<CartItem>,
    totals: CheckoutTotals,
    addresses: List<SavedAddress>,
    bankSettings: BankAccountSettings,
    language: AppLanguage,
    currency: AppCurrency,
    strings: ShopStrings,
    onAddAddress: (SavedAddress) -> Unit,
    onDismiss: () -> Unit,
    onConfirmOrder: (SavedAddress, PaymentMethod, String?, String?, String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedAddressId by remember(addresses) { mutableStateOf(addresses.firstOrNull()?.id.orEmpty()) }
    var selectedBank by remember { mutableStateOf(PaymentMethod.BCEL_ONE) }
    var slipDataUrl by remember { mutableStateOf<String?>(null) }
    var slipNote by remember { mutableStateOf("") }
    var orderNote by remember { mutableStateOf("") }
    var showAddAddress by remember { mutableStateOf(false) }

    val slipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                slipDataUrl = withContext(Dispatchers.IO) {
                    compressUriToDataUrl(context.contentResolver, uri)
                }
            }
        }
    }

    val chosenAddress = addresses.firstOrNull { it.id == selectedAddressId } ?: addresses.firstOrNull()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = strings.checkoutBtn,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )

            // 1. Address selection
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.selectAddressTitle, style = MaterialTheme.typography.titleSmall)
                TextButton(
                    onClick = { showAddAddress = true },
                    modifier = Modifier.testTag("checkout_add_address_button")
                ) {
                    Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.addAddressBtn)
                }
            }

            if (addresses.isEmpty()) {
                OutlinedButton(
                    onClick = { showAddAddress = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.AddLocationAlt, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.addAddressBtn)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    addresses.forEach { addr ->
                        val isSelected = addr.id == chosenAddress?.id
                        Surface(
                            onClick = { selectedAddressId = addr.id },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) SkyPrimaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(CatalogData.carrierDrawableRes(addr.carrierId)),
                                    contentDescription = addr.carrierId,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${addr.province} · ${addr.district}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = addr.shippingBranch.ifBlank { addr.branchName },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Bank Selection
            Text(strings.selectBankTitle, style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PaymentMethod.entries) { bank ->
                    val isSelected = bank == selectedBank
                    Surface(
                        onClick = { selectedBank = bank },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) SkyPrimaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.testTag("checkout_bank_${bank.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Image(
                                painter = painterResource(CatalogData.bankDrawableRes(bank.id)),
                                contentDescription = bank.shortName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                            Text(
                                text = bank.shortName,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }

            // 3. Receiving Account + LAO QR Card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = strings.scanQrPayTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    ProductImage(
                        imagePath = bankSettings.qrCodeImageUrl.ifBlank { "local://img_default_qr" },
                        contentDescription = strings.scanQrPayTitle,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(180.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .padding(6.dp)
                    )
                    Text(
                        text = "${bankSettings.bankName} · ${bankSettings.accountName}",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = bankSettings.accountNumber,
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${strings.grandTotal}: ${CatalogData.formatPrice(totals.total, currency)}",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // 4. Attach Slip
            OutlinedButton(
                onClick = {
                    slipPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("checkout_attach_slip_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = if (slipDataUrl != null) Icons.Rounded.CheckCircle else Icons.Rounded.ReceiptLong,
                    contentDescription = null,
                    tint = if (slipDataUrl != null) VerifiedEmerald else MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (slipDataUrl != null) strings.slipAttached else strings.attachSlipBtn)
            }

            if (slipDataUrl != null) {
                ProductImage(
                    imagePath = slipDataUrl!!,
                    contentDescription = strings.slipAttached,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
            }

            OutlinedTextField(
                value = orderNote,
                onValueChange = { orderNote = it },
                label = { Text("Note (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val addr = chosenAddress ?: return@Button
                    onConfirmOrder(addr, selectedBank, slipDataUrl, slipNote.takeIf { it.isNotBlank() }, orderNote.takeIf { it.isNotBlank() })
                },
                enabled = chosenAddress != null && selectedItems.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("checkout_submit_order_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(strings.submitOrderBtn, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }

    if (showAddAddress) {
        AddAddressDialog(
            language = language,
            strings = strings,
            onDismiss = { showAddAddress = false },
            onSave = { newAddr ->
                onAddAddress(newAddr)
                selectedAddressId = newAddr.id
                showAddAddress = false
            }
        )
    }
}

@Composable
fun ReviewOrderDialog(
    strings: ShopStrings,
    onDismiss: () -> Unit,
    onSubmit: (Int, String) -> Unit
) {
    var rating by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.writeReviewBtn) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..5).forEach { star ->
                        IconButton(onClick = { rating = star }) {
                            Icon(
                                imageVector = if (star <= rating) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = "$star stars",
                                tint = WarningAmber,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text(strings.reviewsTitle) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(rating, comment.ifBlank { "Great quality & fast delivery!" }) },
                modifier = Modifier.testTag("submit_review_confirm_button")
            ) {
                Text(strings.saveBtn)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelBtn) }
        }
    )
}

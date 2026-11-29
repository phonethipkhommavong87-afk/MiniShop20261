package com.minishop.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.minishop.app.data.CatalogData
import com.minishop.app.data.ShopStrings
import com.minishop.app.model.*
import com.minishop.app.ui.components.ColorSwatchRow
import com.minishop.app.ui.components.ProductImage
import com.minishop.app.ui.components.StatusPill
import com.minishop.app.ui.theme.MonoFontFamily
import com.minishop.app.ui.theme.PromoRed
import com.minishop.app.ui.theme.SkyPrimaryContainer
import com.minishop.app.ui.theme.SkyOnPrimaryContainer
import com.minishop.app.ui.theme.VerifiedEmerald
import com.minishop.app.ui.theme.VerifiedEmeraldContainer
import com.minishop.app.ui.theme.WarningAmber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductDetailSheet(
    product: Product,
    language: AppLanguage,
    currency: AppCurrency,
    strings: ShopStrings,
    onDismiss: () -> Unit,
    onAddToCart: (ProductVariant, ProductSize?, Int) -> Unit,
    onBuyNow: (ProductVariant, ProductSize?, Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val variants = remember(product.id) {
        product.variants.ifEmpty { CatalogData.DEFAULT_VARIANTS }
    }
    val sizes = remember(product.id) {
        product.sizes.ifEmpty { CatalogData.defaultSizesFor(product.category) }
    }
    var selectedVariant by remember(product.id) { mutableStateOf(variants.first()) }
    var selectedSize by remember(product.id) { mutableStateOf(sizes.firstOrNull()) }
    var quantity by remember(product.id) { mutableIntStateOf(1) }

    val unitPrice = product.price + (selectedSize?.priceDelta ?: 0L)
    val shippingForSize = CatalogData.getShippingFeeForSize(selectedSize)
    val storeMeta = remember(product.id, language) {
        CatalogData.getProductStoreMeta(product, language)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Hero Image with live color tint preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    ProductImage(
                        imagePath = product.image,
                        contentDescription = product.localizedName(language),
                        tintHex = selectedVariant.colorHex,
                        modifier = Modifier.fillMaxSize()
                    )

                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if ((product.discountPercent ?: 0) > 0) {
                            StatusPill(
                                label = "-${product.discountPercent}%",
                                containerColor = PromoRed,
                                contentColor = Color.White
                            )
                        }
                        if (product.buyOneGetOne) {
                            StatusPill(
                                label = strings.bogoBadge,
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            )
                        }
                    }

                    StatusPill(
                        label = product.sku,
                        containerColor = Color.Black.copy(alpha = 0.55f),
                        contentColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                    )
                }

                // Store + Rating + Title + Price
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = "${storeMeta.store.name} · ${storeMeta.store.localizedCity(language)}",
                        containerColor = SkyPrimaryContainer,
                        contentColor = SkyOnPrimaryContainer
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = WarningAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "${storeMeta.rating} (${storeMeta.reviewCount})",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily)
                        )
                    }
                }

                Text(
                    text = product.localizedName(language),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = CatalogData.formatPrice(unitPrice, currency),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (product.originalPrice != null && product.originalPrice > product.price) {
                        Text(
                            text = CatalogData.formatPrice(product.originalPrice + (selectedSize?.priceDelta ?: 0L), currency),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = MonoFontFamily,
                                textDecoration = TextDecoration.LineThrough
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        label = "${strings.inStock} (${product.stock})",
                        containerColor = VerifiedEmeraldContainer,
                        contentColor = VerifiedEmerald
                    )
                }

                if (product.description.isNotBlank()) {
                    Text(
                        text = product.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (product.specs.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = product.specs,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Color Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${strings.chooseColor}: ${selectedVariant.label}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    ColorSwatchRow(
                        variants = variants,
                        selectedVariantId = selectedVariant.id,
                        onSelect = { selectedVariant = it },
                        dotSize = 30.dp
                    )
                }

                // Size Selector
                if (sizes.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "${strings.chooseSize} · ${strings.shippingFee}: ${CatalogData.formatPrice(shippingForSize, currency)}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(sizes, key = { it.id }) { size ->
                                val isSelected = size.id == selectedSize?.id
                                Surface(
                                    onClick = { selectedSize = size },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) SkyPrimaryContainer else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier.testTag("size_option_${size.id}")
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                        Text(
                                            text = size.label,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = if (isSelected) SkyOnPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (size.dimensionText.isNotBlank()) {
                                            Text(
                                                text = size.dimensionText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (size.priceDelta > 0L) {
                                            Text(
                                                text = "+${CatalogData.formatPrice(size.priceDelta, currency)}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Quantity Stepper
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.quantity,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = { if (quantity > 1) quantity-- },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("detail_qty_minus")
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity")
                        }
                        Text(
                            text = "$quantity",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily)
                        )
                        FilledTonalIconButton(
                            onClick = { if (quantity < product.stock.coerceAtLeast(1)) quantity++ },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("detail_qty_plus")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase quantity")
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Verified Buyer Reviews
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.reviewsTitle,
                        style = MaterialTheme.typography.titleSmall
                    )
                    storeMeta.reviews.forEach { rev ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = rev.reviewerName,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        text = "${"★".repeat(rev.rating)} · ${rev.dateLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = WarningAmber
                                    )
                                }
                                if (rev.variantBought.isNotBlank()) {
                                    Text(
                                        text = rev.variantBought,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = rev.comment,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            // Bottom Sticky Action Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onAddToCart(selectedVariant, selectedSize, quantity)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("detail_add_to_cart_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.addToCart, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            onBuyNow(selectedVariant, selectedSize, quantity)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("detail_buy_now_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(strings.buyNow, maxLines = 1)
                    }
                }
            }
        }
    }
}

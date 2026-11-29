package com.minishop.app.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.minishop.app.data.CatalogData
import com.minishop.app.data.ShopStrings
import com.minishop.app.model.*
import com.minishop.app.ui.theme.MonoFontFamily
import com.minishop.app.ui.theme.PromoRed
import com.minishop.app.ui.theme.VerifiedEmerald
import com.minishop.app.ui.theme.WarningAmber

enum class MainNavTab(val route: String) {
    HOME("home"),
    CART("cart"),
    PROFILE("profile"),
    ADMIN("admin")
}

@Composable
fun ProductImage(
    imagePath: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    tintHex: String? = null,
    contentScale: ContentScale = ContentScale.Crop
) {
    val tintOverlay = remember(tintHex) {
        if (tintHex.isNullOrBlank() || tintHex.equals("#38BDF8", ignoreCase = true) || tintHex.equals("#F8FAFC", ignoreCase = true)) {
            null
        } else {
            runCatching { Color(android.graphics.Color.parseColor(tintHex)) }.getOrNull()
        }
    }

    Box(modifier = modifier) {
        when {
            imagePath.startsWith("data:image") -> {
                val bitmap = remember(imagePath) {
                    runCatching {
                        val b64 = imagePath.substringAfter("base64,", "")
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                    }.getOrNull()
                }
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = contentDescription,
                        contentScale = contentScale,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = painterResource(CatalogData.resolveDrawableRes(imagePath)),
                        contentDescription = contentDescription,
                        contentScale = contentScale,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            imagePath.startsWith("http://") || imagePath.startsWith("https://") -> {
                AsyncImage(
                    model = imagePath,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    error = painterResource(CatalogData.resolveDrawableRes(imagePath)),
                    placeholder = painterResource(CatalogData.resolveDrawableRes(imagePath)),
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Image(
                    painter = painterResource(CatalogData.resolveDrawableRes(imagePath)),
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (tintOverlay != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(tintOverlay.copy(alpha = 0.14f))
            )
        }
    }
}

@Composable
fun ColorSwatchRow(
    variants: List<ProductVariant>,
    selectedVariantId: String,
    onSelect: (ProductVariant) -> Unit,
    dotSize: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        variants.forEach { variant ->
            val swatchColor = remember(variant.colorHex) {
                runCatching { Color(android.graphics.Color.parseColor(variant.colorHex)) }
                    .getOrDefault(Color(0xFF38BDF8))
            }
            val selected = variant.id == selectedVariantId
            Box(
                modifier = Modifier
                    .size(if (selected) dotSize + 4.dp else dotSize)
                    .clip(CircleShape)
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(swatchColor)
                    .clickable { onSelect(variant) }
            )
        }
    }
}

@Composable
fun ProductCard(
    product: Product,
    language: AppLanguage,
    currency: AppCurrency,
    strings: ShopStrings,
    onClick: () -> Unit,
    onQuickAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val storeMeta = remember(product.id, language) {
        CatalogData.getProductStoreMeta(product, language)
    }

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("product_card_${product.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.05f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                ProductImage(
                    imagePath = product.image,
                    contentDescription = product.localizedName(language),
                    modifier = Modifier.fillMaxSize()
                )

                // Top badges
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if ((product.discountPercent ?: 0) > 0) {
                        Surface(
                            color = PromoRed,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "-${product.discountPercent}%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (product.buyOneGetOne) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = strings.bogoBadge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // Quick add FAB-pill
                FilledIconButton(
                    onClick = onQuickAdd,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(40.dp)
                        .testTag("quick_add_${product.id}"),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddShoppingCart,
                        contentDescription = strings.addToCart,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = product.localizedName(language),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = WarningAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${storeMeta.rating}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "· ${strings.soldLabel} ${product.soldCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = CatalogData.formatPrice(product.price, currency),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (product.originalPrice != null && product.originalPrice > product.price) {
                        Text(
                            text = CatalogData.formatPrice(product.originalPrice, currency),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                textDecoration = TextDecoration.LineThrough
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (product.variants.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        product.variants.take(4).forEach { v ->
                            val c = remember(v.colorHex) {
                                runCatching { Color(android.graphics.Color.parseColor(v.colorHex)) }
                                    .getOrDefault(Color(0xFF38BDF8))
                            }
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(0.75.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MiniShopBottomBar(
    currentTab: MainNavTab,
    cartItemCount: Int,
    pendingOrderCount: Int,
    isAdmin: Boolean,
    strings: ShopStrings,
    onSelectTab: (MainNavTab) -> Unit
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        NavigationBarItem(
            selected = currentTab == MainNavTab.HOME,
            onClick = { onSelectTab(MainNavTab.HOME) },
            icon = {
                Icon(
                    imageVector = if (currentTab == MainNavTab.HOME) Icons.Rounded.Storefront else Icons.Rounded.Home,
                    contentDescription = strings.navHome
                )
            },
            label = { Text(strings.navHome, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            modifier = Modifier.testTag("nav_tab_home")
        )

        NavigationBarItem(
            selected = currentTab == MainNavTab.CART,
            onClick = { onSelectTab(MainNavTab.CART) },
            icon = {
                val badgeCount = cartItemCount + pendingOrderCount
                BadgedBox(
                    badge = {
                        if (badgeCount > 0) {
                            Badge(containerColor = PromoRed, contentColor = Color.White) {
                                Text(if (badgeCount > 99) "99+" else "$badgeCount")
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ShoppingBag,
                        contentDescription = strings.navCart
                    )
                }
            },
            label = { Text(strings.navCart, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            modifier = Modifier.testTag("nav_tab_cart")
        )

        NavigationBarItem(
            selected = currentTab == MainNavTab.PROFILE,
            onClick = { onSelectTab(MainNavTab.PROFILE) },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = strings.navProfile
                )
            },
            label = { Text(strings.navProfile, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            modifier = Modifier.testTag("nav_tab_profile")
        )

        if (isAdmin) {
            NavigationBarItem(
                selected = currentTab == MainNavTab.ADMIN,
                onClick = { onSelectTab(MainNavTab.ADMIN) },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = strings.navAdmin
                    )
                },
                label = { Text(strings.navAdmin, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("nav_tab_admin")
            )
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

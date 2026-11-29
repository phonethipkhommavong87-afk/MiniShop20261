package com.minishop.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.minishop.app.R
import com.minishop.app.data.CatalogData
import com.minishop.app.data.ShopStrings
import com.minishop.app.model.*
import com.minishop.app.ui.components.AddAddressDialog
import com.minishop.app.ui.components.StatusPill
import com.minishop.app.ui.theme.*

@Composable
fun ProfileScreen(
    profile: CustomerProfile,
    userEmail: String?,
    isAdmin: Boolean,
    language: AppLanguage,
    currency: AppCurrency,
    notifications: List<AppNotification>,
    strings: ShopStrings,
    onSaveProfile: (String, String) -> Unit,
    onAddAddress: (SavedAddress) -> Unit,
    onRemoveAddress: (String) -> Unit,
    onSaveBank: (SavedBankAccount) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onCurrencyChange: (AppCurrency) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showEditProfile by remember { mutableStateOf(false) }
    var showAddAddress by remember { mutableStateOf(false) }
    var showEditBank by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Member Header Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!profile.avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = profile.avatarUrl,
                            contentDescription = profile.fullName,
                            contentScale = ContentScale.Crop,
                            error = painterResource(R.drawable.logo_minishop),
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Surface(
                            color = SkyPrimaryContainer,
                            shape = CircleShape,
                            modifier = Modifier.size(62.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = profile.fullName,
                                    tint = SkyPrimary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = profile.fullName.ifBlank { "Mini Shop Member" },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            if (isAdmin) {
                                StatusPill("ADMIN", SkyPrimaryContainer, SkyOnPrimaryContainer)
                            }
                        }
                        if (!userEmail.isNullOrBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${profile.customerId} · ${profile.phone}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    IconButton(
                        onClick = { showEditProfile = true },
                        modifier = Modifier.testTag("profile_edit_button")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit profile")
                    }
                }
            }
        }

        // Language & Currency Selector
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
                        text = strings.languageCurrency,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AppLanguage.entries) { lang ->
                            FilterChip(
                                selected = lang == language,
                                onClick = { onLanguageChange(lang) },
                                label = { Text("${lang.flag} ${lang.nativeLabel}") },
                                modifier = Modifier.testTag("profile_lang_${lang.code}")
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AppCurrency.entries) { curr ->
                            FilterChip(
                                selected = curr == currency,
                                onClick = { onCurrencyChange(curr) },
                                label = { Text("${curr.flag} ${curr.code} (${curr.symbol})") },
                                modifier = Modifier.testTag("profile_currency_${curr.code}")
                            )
                        }
                    }
                }
            }
        }

        // Saved Addresses (max 3)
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.savedAddresses} (${profile.addresses.size}/3)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        if (profile.addresses.size < 3) {
                            TextButton(
                                onClick = { showAddAddress = true },
                                modifier = Modifier.testTag("profile_add_address_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(strings.addAddressBtn)
                            }
                        }
                    }

                    if (profile.addresses.isEmpty()) {
                        Text(
                            text = "No delivery address saved yet",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        profile.addresses.forEach { addr ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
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
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${addr.province} · ${addr.district}", style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            addr.shippingBranch.ifBlank { addr.branchName },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onRemoveAddress(addr.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete address", tint = PromoRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Linked Bank Account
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.linkedBank,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        TextButton(
                            onClick = { showEditBank = true },
                            modifier = Modifier.testTag("profile_edit_bank_button")
                        ) {
                            Text(if (profile.bankAccounts.isEmpty()) strings.saveBtn else "Edit")
                        }
                    }
                    val linked = profile.bankAccounts.firstOrNull()
                    if (linked == null) {
                        Text(
                            text = "BCEL One / LDB / JDB / INDOCHINA",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(CatalogData.bankDrawableRes(linked.bankId)),
                                contentDescription = linked.bankName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Column {
                                Text("${linked.bankName} · ${linked.accountName}", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    linked.accountNumber,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Notifications
        if (notifications.isNotEmpty()) {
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
                        Text(
                            text = strings.notificationsTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        notifications.take(5).forEach { n ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(n.title, style = MaterialTheme.typography.labelLarge)
                                        Text(n.timeLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(n.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sign Out Button
        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = PromoRed),
                border = BorderStroke(1.dp, PromoRed.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("profile_sign_out_button")
            ) {
                Icon(Icons.Rounded.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.signOutBtn, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            }
        }
    }

    if (showEditProfile) {
        var nameInput by remember { mutableStateOf(profile.fullName) }
        var phoneInput by remember { mutableStateOf(profile.phone) }
        AlertDialog(
            onDismissRequest = { showEditProfile = false },
            title = { Text(strings.profileTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text(strings.fullNameLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text(strings.phoneLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveProfile(nameInput, phoneInput)
                    showEditProfile = false
                }) { Text(strings.saveBtn) }
            },
            dismissButton = { TextButton(onClick = { showEditProfile = false }) { Text(strings.cancelBtn) } }
        )
    }

    if (showAddAddress) {
        AddAddressDialog(
            language = language,
            strings = strings,
            onDismiss = { showAddAddress = false },
            onSave = {
                onAddAddress(it)
                showAddAddress = false
            }
        )
    }

    if (showEditBank) {
        val current = profile.bankAccounts.firstOrNull()
        var bankMethod by remember { mutableStateOf(PaymentMethod.fromId(current?.bankId)) }
        var accName by remember { mutableStateOf(current?.accountName.orEmpty()) }
        var accNum by remember { mutableStateOf(current?.accountNumber.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditBank = false },
            title = { Text(strings.linkedBank) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(PaymentMethod.entries) { m ->
                            FilterChip(
                                selected = m == bankMethod,
                                onClick = { bankMethod = m },
                                label = { Text(m.shortName) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = accName,
                        onValueChange = { accName = it },
                        label = { Text("Account Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = accNum,
                        onValueChange = { accNum = it },
                        label = { Text("Account Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveBank(
                            SavedBankAccount(
                                id = current?.id ?: "bank-${System.currentTimeMillis()}",
                                bankId = bankMethod.id,
                                bankName = bankMethod.shortName,
                                accountName = accName.trim(),
                                accountNumber = accNum.trim(),
                                createdAt = current?.createdAt.orEmpty()
                            )
                        )
                        showEditBank = false
                    },
                    enabled = accName.isNotBlank() && accNum.isNotBlank()
                ) { Text(strings.saveBtn) }
            },
            dismissButton = { TextButton(onClick = { showEditBank = false }) { Text(strings.cancelBtn) } }
        )
    }
}

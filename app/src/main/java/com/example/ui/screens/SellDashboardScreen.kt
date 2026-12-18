package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.AccountType
import com.example.data.model.CampusFormatters
import com.example.data.model.Order
import com.example.data.model.OrderStatus
import com.example.data.model.Product
import com.example.data.model.UiState
import com.example.data.model.UserProfile

@Composable
fun SellDashboardScreen(
    userProfile: UserProfile?,
    myProductsState: UiState<List<Product>>,
    myOrdersState: UiState<List<Order>>,
    currentUserId: String,
    onCreateListingClick: () -> Unit,
    onUpgradeMerchantClick: () -> Unit,
    onProductClick: (Product) -> Unit,
    onToggleOutOfStock: (Product) -> Unit,
    onAdjustStock: (Product, Long) -> Unit,
    onDeleteProduct: (String) -> Unit,
    onUpdateOrderStatus: (String, OrderStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Seller Hub",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (userProfile?.resolvedAccountType == AccountType.MERCHANT) {
                            userProfile.effectiveSellerTitle
                        } else {
                            "List campus items & manage stock"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onCreateListingClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("sell_new_listing_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New Item")
                }
            }
        }

        // Merchant Account Creation Upsell if user is currently Student Buyer
        if (userProfile?.resolvedAccountType != AccountType.MERCHANT) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Storefront,
                            contentDescription = "Merchant storefront",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Create a Campus Merchant Account",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Set up a custom storefront name and appear in the Campus Merchants directory.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onUpgradeMerchantClick,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("upgrade_to_merchant_button")
                        ) {
                            Text("Create")
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Your Listings & Stock",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        when (myProductsState) {
            is UiState.Loading -> {
                item {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp)
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Text(
                        text = myProductsState.message,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            is UiState.Success -> {
                if (myProductsState.data.isEmpty()) {
                    item {
                        EmptyStateBanner(
                            title = "No listings posted yet",
                            subtitle = "Upload product photos or a video demo and reach verified students on campus.",
                            actionLabel = "Create First Listing",
                            onActionClick = onCreateListingClick
                        )
                    }
                } else {
                    items(myProductsState.data, key = { it.id }) { product ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onProductClick(product) }
                                .testTag("seller_product_card_${product.id}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    ) {
                                        val thumb = product.imageUrls.firstOrNull()
                                        if (!thumb.isNullOrBlank()) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context).data(thumb).crossfade(true).build(),
                                                contentDescription = product.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = product.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = CampusFormatters.formatPriceCents(product.priceCents),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        StockStatusPill(
                                            stockCount = product.stockCount,
                                            outOfStock = product.outOfStock
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteProduct(product.id) },
                                        modifier = Modifier.testTag("delete_product_${product.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete listing",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    // Stock stepper with 48.dp touch targets
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "Stock:",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        IconButton(
                                            onClick = { onAdjustStock(product, -1L) },
                                            enabled = product.stockCount > 0L,
                                            modifier = Modifier.testTag("dec_stock_${product.id}")
                                        ) {
                                            Icon(Icons.Filled.Remove, contentDescription = "Decrease stock", modifier = Modifier.size(18.dp))
                                        }
                                        Text(
                                            text = product.stockCount.toString(),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        IconButton(
                                            onClick = { onAdjustStock(product, 1L) },
                                            modifier = Modifier.testTag("inc_stock_${product.id}")
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = "Increase stock", modifier = Modifier.size(18.dp))
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "Out of Stock",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Switch(
                                            checked = !product.isAvailable,
                                            onCheckedChange = { onToggleOutOfStock(product) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("out_of_stock_switch_${product.id}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Incoming Sales Orders
        if (myOrdersState is UiState.Success) {
            val incomingOrders = myOrdersState.data.filter { it.sellerId == currentUserId }
            if (incomingOrders.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Incoming Meetup Orders",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(incomingOrders, key = { it.id }) { order ->
                    OrderManageCard(
                        order = order,
                        isSeller = true,
                        onUpdateStatus = { status -> onUpdateOrderStatus(order.id, status) }
                    )
                }
            }
        }
    }
}

@Composable
fun OrderManageCard(
    order: Order,
    isSeller: Boolean,
    onUpdateStatus: (OrderStatus) -> Unit
) {
    val status = order.resolvedStatus
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = order.productTitle,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = status.label,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isSeller) {
                    "Buyer: ${order.buyerName} · ${CampusFormatters.formatPriceCents(order.totalCents)}"
                } else {
                    "Seller: ${order.sellerName} · ${CampusFormatters.formatPriceCents(order.totalCents)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Pickup: ${order.pickupLocation}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (status == OrderStatus.PENDING || status == OrderStatus.CONFIRMED) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isSeller && status == OrderStatus.PENDING) {
                        Button(
                            onClick = { onUpdateStatus(OrderStatus.CONFIRMED) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Confirm")
                        }
                    }
                    if (isSeller) {
                        OutlinedButton(
                            onClick = { onUpdateStatus(OrderStatus.COMPLETED) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Mark Sold")
                        }
                    }
                    OutlinedButton(
                        onClick = { onUpdateStatus(OrderStatus.CANCELLED) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Cancel")
                    }
                }
            }
        }
    }
}

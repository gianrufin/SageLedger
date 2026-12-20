package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalConvenienceStore
import androidx.compose.material.icons.rounded.LocalGroceryStore
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CurrencyFormatter
import com.example.core.LedgerAnalytics
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryDisplayInfo
import com.example.data.model.PaymentSource
import com.example.data.model.SpendingCategory
import com.example.data.model.SpendingTransaction
import com.example.ui.theme.BentoEyebrowStyle
import com.example.ui.theme.LocalLedgerExtraColors
import com.example.ui.theme.LocalPrivacyMask
import com.example.ui.theme.TabularAmountStyle

data class CategoryIconOption(
    val key: String,
    val label: String,
    val icon: ImageVector
)

object CategoryIconCatalog {
    val options: List<CategoryIconOption> = listOf(
        CategoryIconOption("restaurant", "Dining", Icons.Rounded.Restaurant),
        CategoryIconOption("coffee", "Coffee", Icons.Rounded.LocalCafe),
        CategoryIconOption("grocery", "Grocery", Icons.Rounded.LocalGroceryStore),
        CategoryIconOption("car", "Transport", Icons.Rounded.DirectionsCar),
        CategoryIconOption("convenience", "Mini-Mart", Icons.Rounded.LocalConvenienceStore),
        CategoryIconOption("movie", "Fun", Icons.Rounded.Movie),
        CategoryIconOption("music", "Music", Icons.Rounded.MusicNote),
        CategoryIconOption("pets", "Pets", Icons.Rounded.Pets),
        CategoryIconOption("health", "Health", Icons.Rounded.Favorite),
        CategoryIconOption("fitness", "Fitness", Icons.Rounded.FitnessCenter),
        CategoryIconOption("subscriptions", "Subs", Icons.Rounded.Subscriptions),
        CategoryIconOption("spa", "Self-Care", Icons.Rounded.Spa),
        CategoryIconOption("school", "Learn", Icons.Rounded.School),
        CategoryIconOption("book", "Books", Icons.AutoMirrored.Rounded.MenuBook),
        CategoryIconOption("gift", "Gifts", Icons.Rounded.CardGiftcard),
        CategoryIconOption("devices", "Tech", Icons.Rounded.Devices),
        CategoryIconOption("bolt", "Utilities", Icons.Rounded.Bolt),
        CategoryIconOption("shopping", "Shop", Icons.Rounded.ShoppingBag),
        CategoryIconOption("flight", "Travel", Icons.Rounded.Flight),
        CategoryIconOption("home", "Home", Icons.Rounded.Home),
        CategoryIconOption("work", "Work", Icons.Rounded.WorkOutline),
        CategoryIconOption("child", "Family", Icons.Rounded.ChildCare),
        CategoryIconOption("star", "Star", Icons.Rounded.Star),
        CategoryIconOption("receipt", "Other", Icons.AutoMirrored.Rounded.ReceiptLong)
    )

    private val byKey: Map<String, ImageVector> = options.associate { it.key to it.icon }

    fun iconForKey(key: String?): ImageVector =
        byKey[key?.lowercase()?.trim()] ?: Icons.AutoMirrored.Rounded.ReceiptLong
}

fun SpendingCategory.icon(): ImageVector =
    CategoryIconCatalog.iconForKey(defaultIconKey)

fun CategoryDisplayInfo.icon(): ImageVector =
    CategoryIconCatalog.iconForKey(iconKey)

fun PaymentSource.icon(): ImageVector = when (this) {
    PaymentSource.GOOGLE_PAY -> Icons.Rounded.AccountBalanceWallet
    PaymentSource.E_WALLET -> Icons.Rounded.QrCode2
    PaymentSource.CREDIT_CARD -> Icons.Rounded.CreditCard
    PaymentSource.SMS_ALERT -> Icons.Rounded.Sms
    PaymentSource.CASH -> Icons.Rounded.Payments
    PaymentSource.MANUAL -> Icons.Rounded.Edit
}

fun Modifier.springPressScale(pressedScale: Float = 0.97f): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = LedgerMotion.SnappyPressSpring,
        label = "pressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    tryAwaitRelease()
                    pressed = false
                }
            )
        }
}

/**
 * Displays currency with tabular Plus Jakarta Sans contrast:
 * major digits ExtraBold in primary ink, fractional `.cents` softer Medium weight.
 */
@Composable
fun SplitCurrencyText(
    amountCents: Long,
    currencyCode: String,
    modifier: Modifier = Modifier,
    style: TextStyle = TabularAmountStyle.copy(fontSize = 44.sp),
    color: Color = MaterialTheme.colorScheme.onSurface,
    fractionAlpha: Float = 0.48f,
    showPlusSign: Boolean = false,
    prefix: String = ""
) {
    val isPrivacyMasked = LocalPrivacyMask.current
    if (isPrivacyMasked) {
        Text(
            text = MASKED_AMOUNT_TEXT,
            style = style.copy(color = color, fontWeight = FontWeight.ExtraBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
        )
        return
    }
    val formatted = remember(amountCents, currencyCode, showPlusSign, prefix) {
        prefix + CurrencyFormatter.formatCents(amountCents, currencyCode, showPlusSign = showPlusSign)
    }
    val dotIdx = formatted.lastIndexOf('.')
    val annotated = remember(formatted, color, fractionAlpha, style) {
        buildAnnotatedString {
            if (dotIdx in 1 until formatted.length - 1) {
                withStyle(SpanStyle(color = color, fontWeight = FontWeight.ExtraBold)) {
                    append(formatted.substring(0, dotIdx))
                }
                withStyle(
                    SpanStyle(
                        color = color.copy(alpha = fractionAlpha),
                        fontWeight = FontWeight.Medium
                    )
                ) {
                    append(formatted.substring(dotIdx))
                }
            } else {
                withStyle(SpanStyle(color = color, fontWeight = FontWeight.ExtraBold)) {
                    append(formatted)
                }
            }
        }
    }
    Text(
        text = annotated,
        style = style,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/**
 * Smoked-slate Dark Bento card container with translucent hairline edge.
 */
@Composable
fun CrispCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = LocalLedgerExtraColors.current.hairlineBorder,
    borderWidth: Dp = 0.8.dp,
    accentGlowColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    @Suppress("UNUSED_VARIABLE")
    val ignoredGlow = accentGlowColor
    val borderStroke = BorderStroke(borderWidth, borderColor)

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = containerColor,
            border = borderStroke,
            modifier = modifier
        ) {
            Column(content = content)
        }
    } else {
        Surface(
            shape = shape,
            color = containerColor,
            border = borderStroke,
            modifier = modifier
        ) {
            Column(content = content)
        }
    }
}

/**
 * Clean bento transaction row supporting:
 * - Swipe Right (`StartToEnd`) on unreviewed alerts to confirm
 * - Swipe Left (`EndToStart`) on any transaction when [onSwipeDelete] is provided
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerTransactionRow(
    transaction: SpendingTransaction,
    currencyCode: String,
    onClick: () -> Unit,
    onSwipeConfirm: (SpendingTransaction) -> Unit,
    onSwipeDelete: ((SpendingTransaction) -> Unit)? = null,
    categoryInfo: CategoryDisplayInfo = CategoryCatalog.resolve(transaction.category),
    showBottomDivider: Boolean = true,
    modifier: Modifier = Modifier,
    dismissOutOnConfirm: Boolean = false,
    tripName: String? = null
) {
    val extraColors = LocalLedgerExtraColors.current
    val canSwipeConfirm = transaction.needsReview
    val canSwipeDelete = onSwipeDelete != null
    val latestOnConfirm by rememberUpdatedState(onSwipeConfirm)
    val latestOnDelete by rememberUpdatedState(onSwipeDelete)

    Column(modifier = modifier.fillMaxWidth()) {
        if (!canSwipeConfirm && !canSwipeDelete) {
            LedgerRowContent(
                transaction = transaction,
                currencyCode = currencyCode,
                categoryInfo = categoryInfo,
                tripName = tripName,
                onClick = onClick
            )
        } else {
            key(transaction.id, canSwipeConfirm, canSwipeDelete) {
                val dismissState = rememberSwipeToDismissBoxState(
                    confirmValueChange = { value ->
                        when (value) {
                            SwipeToDismissBoxValue.StartToEnd -> {
                                if (canSwipeConfirm) {
                                    latestOnConfirm(transaction)
                                    dismissOutOnConfirm
                                } else {
                                    false
                                }
                            }
                            SwipeToDismissBoxValue.EndToStart -> {
                                val deleter = latestOnDelete
                                if (deleter != null) {
                                    deleter(transaction)
                                    true
                                } else {
                                    false
                                }
                            }
                            SwipeToDismissBoxValue.Settled -> false
                        }
                    }
                )
                SwipeToDismissBox(
                    state = dismissState,
                    enableDismissFromStartToEnd = canSwipeConfirm,
                    enableDismissFromEndToStart = canSwipeDelete,
                    backgroundContent = {
                        val target = dismissState.targetValue
                        val iconScale by animateFloatAsState(
                            targetValue = if (target != SwipeToDismissBoxValue.Settled) 1.12f else 0.86f,
                            animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
                            label = "swipeIconScale"
                        )
                        when (dismissState.dismissDirection) {
                            SwipeToDismissBoxValue.StartToEnd -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(extraColors.positiveGreen)
                                        .padding(horizontal = 20.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Confirm alert",
                                            tint = Color.White,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .graphicsLayer {
                                                    scaleX = iconScale
                                                    scaleY = iconScale
                                                }
                                        )
                                        Text(
                                            text = "Confirm",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                            SwipeToDismissBoxValue.EndToStart -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(extraColors.expenseCoral)
                                        .padding(horizontal = 20.dp),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Delete",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete transaction",
                                            tint = Color.White,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .graphicsLayer {
                                                    scaleX = iconScale
                                                    scaleY = iconScale
                                                }
                                        )
                                    }
                                }
                            }
                            SwipeToDismissBoxValue.Settled -> {
                                Box(modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                ) {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        LedgerRowContent(
                            transaction = transaction,
                            currencyCode = currencyCode,
                            categoryInfo = categoryInfo,
                            tripName = tripName,
                            onClick = onClick
                        )
                    }
                }
            }
        }

        if (showBottomDivider) {
            HorizontalDivider(
                thickness = 0.8.dp,
                color = extraColors.hairlineBorder,
                modifier = Modifier.padding(start = 70.dp, end = 16.dp)
            )
        }
    }
}

@Composable
private fun LedgerRowContent(
    transaction: SpendingTransaction,
    currencyCode: String,
    categoryInfo: CategoryDisplayInfo,
    tripName: String? = null,
    onClick: () -> Unit
) {
    val source = transaction.paymentSourceEnum
    val extraColors = LocalLedgerExtraColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 68.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("transaction_row_${transaction.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.size(42.dp)) {
            Surface(
                shape = RoundedCornerShape(13.dp),
                color = categoryInfo.color.copy(alpha = if (extraColors.isDark) 0.14f else 0.12f),
                border = BorderStroke(
                    0.8.dp,
                    categoryInfo.color.copy(alpha = if (extraColors.isDark) 0.25f else 0.18f)
                ),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = categoryInfo.icon(),
                        contentDescription = categoryInfo.displayName,
                        tint = categoryInfo.color,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (transaction.needsReview) {
                Surface(
                    shape = CircleShape,
                    color = extraColors.expenseCoral,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(11.dp)
                ) {}
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = transaction.merchant,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!tripName.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = extraColors.cobaltContainer
                    ) {
                        Text(
                            text = tripName,
                            style = BentoEyebrowStyle.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.1.sp
                            ),
                            color = extraColors.onCobaltContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${categoryInfo.shortLabel} · ${source.shortLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (source == PaymentSource.E_WALLET && !transaction.needsReview) {
                        extraColors.eWalletTint
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (transaction.needsReview) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = extraColors.expenseCoralContainer
                    ) {
                        Text(
                            text = "Unreviewed",
                            style = BentoEyebrowStyle.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.1.sp
                            ),
                            color = extraColors.onExpenseCoralContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val isPrivacyMasked = LocalPrivacyMask.current
            Text(
                text = maskedAmount(
                    isPrivacyMasked,
                    "-${CurrencyFormatter.formatCents(transaction.amountCents, currencyCode)}"
                ),
                style = TabularAmountStyle.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                maxLines = 1
            )
            Text(
                text = LedgerAnalytics.formatDateTime(transaction.occurredAtMillis),
                style = BentoEyebrowStyle.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.2.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeableTransactionRowCard(
    transaction: SpendingTransaction,
    currencyCode: String,
    onClick: () -> Unit,
    onSwipeConfirm: (SpendingTransaction) -> Unit,
    onSwipeDelete: ((SpendingTransaction) -> Unit)? = null,
    categoryInfo: CategoryDisplayInfo = CategoryCatalog.resolve(transaction.category),
    modifier: Modifier = Modifier,
    dismissOutOnConfirm: Boolean = false,
    tripName: String? = null
) {
    CrispCard(
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
    ) {
        LedgerTransactionRow(
            transaction = transaction,
            currencyCode = currencyCode,
            onClick = onClick,
            onSwipeConfirm = onSwipeConfirm,
            onSwipeDelete = onSwipeDelete,
            categoryInfo = categoryInfo,
            showBottomDivider = false,
            dismissOutOnConfirm = dismissOutOnConfirm,
            tripName = tripName
        )
    }
}

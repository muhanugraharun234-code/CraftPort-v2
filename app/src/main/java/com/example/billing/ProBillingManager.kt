package com.example.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "ProBillingManager"

/**
 * Configure matching product IDs in Google Play Console before publishing:
 * - Subscriptions: "modforge_pro_argon_monthly", "modforge_pro_argon_yearly"
 * - One-time purchase: "modforge_pro_argon_lifetime"
 */
object ProProductCatalog {
    const val SUB_MONTHLY = "modforge_pro_argon_monthly"
    const val SUB_YEARLY = "modforge_pro_argon_yearly"
    const val INAPP_LIFETIME = "modforge_pro_argon_lifetime"

    val SUBSCRIPTION_IDS = listOf(SUB_MONTHLY, SUB_YEARLY)
    val ONE_TIME_IDS = listOf(INAPP_LIFETIME)
    val ALL_IDS = SUBSCRIPTION_IDS + ONE_TIME_IDS
}

data class ProPlanOffer(
    val productId: String,
    val title: String,
    val subtitle: String,
    val formattedPrice: String?,
    val productType: String,
    val badgeText: String? = null,
    val productDetails: ProductDetails? = null
) {
    val isPurchasable: Boolean get() = productDetails != null
}

data class ProEntitlementState(
    val isProUnlocked: Boolean = false,
    val activeProductId: String? = null,
    val isConnecting: Boolean = false,
    val isStoreConnected: Boolean = false,
    val isPendingTransaction: Boolean = false,
    val offers: List<ProPlanOffer> = defaultCatalogOffers(),
    val statusMessage: String? = null
) {
    companion object {
        fun defaultCatalogOffers(): List<ProPlanOffer> = listOf(
            ProPlanOffer(
                productId = ProProductCatalog.SUB_MONTHLY,
                title = "Pro Bulanan (Gemini Argon)",
                subtitle = "Akses penuh Gemini 4 Argon Pro & AI Refiner per bulan",
                formattedPrice = null,
                productType = BillingClient.ProductType.SUBS
            ),
            ProPlanOffer(
                productId = ProProductCatalog.SUB_YEARLY,
                title = "Pro Tahunan (Hemat)",
                subtitle = "Paket tahunan untuk modder aktif & proyek besar",
                formattedPrice = null,
                productType = BillingClient.ProductType.SUBS,
                badgeText = "POPULER"
            ),
            ProPlanOffer(
                productId = ProProductCatalog.INAPP_LIFETIME,
                title = "Akses Pro Sekali Beli",
                subtitle = "Buka Gemini 4 Argon Pro permanen dalam satu transaksi",
                formattedPrice = null,
                productType = BillingClient.ProductType.INAPP
            )
        )
    }
}

class ProBillingManager(context: Context) : PurchasesUpdatedListener {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _entitlementState = MutableStateFlow(ProEntitlementState())
    val entitlementState: StateFlow<ProEntitlementState> = _entitlementState.asStateFlow()

    private var reconnectAttempt = 0
    private val acknowledgedSubs = mutableSetOf<String>()
    private val acknowledgedInApp = mutableSetOf<String>()

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build()
        )
        .build()

    init {
        connectToPlayBilling()
    }

    fun connectToPlayBilling() {
        if (billingClient.isReady) {
            refreshEntitlements()
            return
        }
        _entitlementState.update {
            it.copy(
                isConnecting = true,
                statusMessage = "Menghubungkan ke Google Play Billing..."
            )
        }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    reconnectAttempt = 0
                    _entitlementState.update {
                        it.copy(
                            isConnecting = false,
                            isStoreConnected = true,
                            statusMessage = "Terhubung ke Google Play."
                        )
                    }
                    queryAllCatalogProducts()
                    refreshEntitlements()
                } else {
                    Log.w(TAG, "Billing setup failed (${billingResult.responseCode}): ${billingResult.debugMessage}")
                    _entitlementState.update {
                        it.copy(
                            isConnecting = false,
                            isStoreConnected = false,
                            statusMessage = "Google Play Billing tidak tersedia di perangkat/emulator ini (${billingResult.debugMessage.ifBlank { "kode ${billingResult.responseCode}" }})."
                        )
                    }
                }
            }

            override fun onBillingServiceDisconnected() {
                _entitlementState.update { it.copy(isStoreConnected = false) }
                if (reconnectAttempt < 3) {
                    val delayMs = 1000L shl reconnectAttempt
                    reconnectAttempt++
                    scope.launch {
                        delay(delayMs)
                        connectToPlayBilling()
                    }
                }
            }
        })
    }

    fun refreshEntitlements() {
        if (!billingClient.isReady) {
            connectToPlayBilling()
            return
        }
        acknowledgedSubs.clear()
        acknowledgedInApp.clear()

        billingClient.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        ) { subsResult, subsPurchases ->
            if (subsResult.responseCode == BillingClient.BillingResponseCode.OK) {
                processPurchases(subsPurchases, fromSubs = true)
            }
            billingClient.queryPurchasesAsync(
                QueryPurchasesParams.newBuilder()
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build()
            ) { inAppResult, inAppPurchases ->
                if (inAppResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    processPurchases(inAppPurchases, fromSubs = false)
                }
            }
        }
    }

    private fun queryAllCatalogProducts() {
        if (!billingClient.isReady) return

        val subProducts = ProProductCatalog.SUBSCRIPTION_IDS.map { id ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(id)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        }
        val inAppProducts = ProProductCatalog.ONE_TIME_IDS.map { id ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(id)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        }

        val collected = mutableMapOf<String, ProductDetails>()

        billingClient.queryProductDetailsAsync(
            QueryProductDetailsParams.newBuilder().setProductList(subProducts).build()
        ) { subResult, subDetails ->
            if (subResult.responseCode == BillingClient.BillingResponseCode.OK) {
                subDetails.forEach { collected[it.productId] = it }
            }
            billingClient.queryProductDetailsAsync(
                QueryProductDetailsParams.newBuilder().setProductList(inAppProducts).build()
            ) { inAppResult, inAppDetails ->
                if (inAppResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    inAppDetails.forEach { collected[it.productId] = it }
                }
                applyQueriedProductDetails(collected)
            }
        }
    }

    private fun applyQueriedProductDetails(detailsMap: Map<String, ProductDetails>) {
        if (detailsMap.isEmpty()) {
            _entitlementState.update {
                it.copy(
                    statusMessage = "Katalog langganan Google Play belum dipublikasikan di Play Console untuk aplikasi ini. Model gratis tetap dapat digunakan penuh."
                )
            }
            return
        }

        val updatedOffers = ProEntitlementState.defaultCatalogOffers().map { template ->
            val details = detailsMap[template.productId]
            if (details == null) {
                template
            } else {
                val price = if (template.productType == BillingClient.ProductType.SUBS) {
                    details.subscriptionOfferDetails
                        ?.firstOrNull()
                        ?.pricingPhases
                        ?.pricingPhaseList
                        ?.firstOrNull()
                        ?.formattedPrice
                } else {
                    details.oneTimePurchaseOfferDetails?.formattedPrice
                }
                template.copy(
                    title = details.name.ifBlank { template.title },
                    formattedPrice = price,
                    productDetails = details
                )
            }
        }

        _entitlementState.update {
            it.copy(
                offers = updatedOffers,
                statusMessage = "Harga paket langganan Google Play berhasil dimuat."
            )
        }
    }

    fun launchPurchaseFlow(activity: Activity, offer: ProPlanOffer): String? {
        if (!billingClient.isReady) {
            connectToPlayBilling()
            return "Google Play Billing belum terhubung. Coba beberapa saat lagi."
        }
        val details = offer.productDetails
            ?: return "Produk '${offer.productId}' belum terdaftar di Google Play Console untuk build ini."

        val productParamsBuilder = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)

        if (offer.productType == BillingClient.ProductType.SUBS) {
            val offerToken = details.subscriptionOfferDetails?.firstOrNull()?.offerToken
                ?: return "Penawaran langganan tidak tersedia dari Google Play."
            productParamsBuilder.setOfferToken(offerToken)
        }

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParamsBuilder.build()))
            .build()

        val result = billingClient.launchBillingFlow(activity, flowParams)
        return when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> null
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                refreshEntitlements()
                "Anda sudah memiliki paket Pro ini. Memulihkan akses..."
            }
            else -> "Gagal membuka pembayaran Google Play (${result.debugMessage.ifBlank { "kode ${result.responseCode}" }})."
        }
    }

    override fun onPurchasesUpdated(
        billingResult: BillingResult,
        purchases: MutableList<Purchase>?
    ) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (!purchases.isNullOrEmpty()) {
                    processPurchases(purchases, fromSubs = null)
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _entitlementState.update {
                    it.copy(statusMessage = "Pembelian dibatalkan.")
                }
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                refreshEntitlements()
            }
            else -> {
                _entitlementState.update {
                    it.copy(
                        statusMessage = "Pembayaran gagal: ${billingResult.debugMessage.ifBlank { "kode ${billingResult.responseCode}" }}"
                    )
                }
            }
        }
    }

    private fun processPurchases(purchases: List<Purchase>, fromSubs: Boolean?) {
        var foundPurchasedId: String? = null
        var hasPending = false

        purchases.forEach { purchase ->
            val matchingProduct = purchase.products.firstOrNull { it in ProProductCatalog.ALL_IDS }
                ?: return@forEach

            when (purchase.purchaseState) {
                Purchase.PurchaseState.PURCHASED -> {
                    foundPurchasedId = matchingProduct
                    if (!purchase.isAcknowledged) {
                        acknowledgePurchase(purchase)
                    }
                }
                Purchase.PurchaseState.PENDING -> {
                    hasPending = true
                }
                else -> Unit
            }
        }

        if (fromSubs == true) {
            acknowledgedSubs.clear()
            foundPurchasedId?.let { acknowledgedSubs.add(it) }
        } else if (fromSubs == false) {
            acknowledgedInApp.clear()
            foundPurchasedId?.let { acknowledgedInApp.add(it) }
        } else if (foundPurchasedId != null) {
            acknowledgedSubs.add(foundPurchasedId)
        }

        val activeId = (acknowledgedSubs + acknowledgedInApp).firstOrNull() ?: foundPurchasedId
        val unlocked = activeId != null

        _entitlementState.update { state ->
            state.copy(
                isProUnlocked = unlocked,
                activeProductId = activeId,
                isPendingTransaction = hasPending,
                statusMessage = when {
                    unlocked -> "ModForge Pro aktif! Gemini 4 Argon Pro siap digunakan."
                    hasPending -> "Pembayaran masih tertunda. Akses Pro aktif otomatis setelah diselesaikan."
                    else -> state.statusMessage
                }
            )
        }
    }

    private fun acknowledgePurchase(purchase: Purchase) {
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        billingClient.acknowledgePurchase(params) { result ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                Log.w(TAG, "Failed to acknowledge purchase: ${result.debugMessage}")
            }
        }
    }

    fun destroy() {
        scope.cancel()
        if (billingClient.isReady) {
            billingClient.endConnection()
        }
    }
}

package com.profitlens.app.billing

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import com.profitlens.app.NativeSubscription
import com.profitlens.app.ProfitLensRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GooglePlayBillingManager(
    context: Context,
    private val activity: Activity,
    private val repository: ProfitLensRepository,
    private val onEntitlementUpdated: (NativeSubscription) -> Unit
) : PurchasesUpdatedListener {
    companion object {
        const val PRO_PRODUCT_ID = "profitlens_pro_monthly"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val billingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    private var productDetails: ProductDetails? = null
    private var offerToken: String? = null
    var displayPrice by mutableStateOf("Google Play fiyatı kontrol ediliyor…")
        private set
    var statusMessage by mutableStateOf("Google Play bağlantısı hazırlanıyor.")
        private set
    var productAvailable by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set

    fun connect() {
        if (billingClient.isReady) {
            queryProduct()
            return
        }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    queryProduct()
                    restorePurchases()
                } else {
                    statusMessage = "Google Play bağlantısı kurulamadı: ${result.debugMessage}"
                }
            }

            override fun onBillingServiceDisconnected() {
                statusMessage = "Google Play bağlantısı kesildi. Yeniden denenecek."
            }
        })
    }

    private fun queryProduct() {
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PRO_PRODUCT_ID)
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(listOf(product))
            .build()

        billingClient.queryProductDetailsAsync(params) { result, detailsResult ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                productAvailable = false
                displayPrice = "Fiyat bilgisi alınamadı"
                statusMessage = "Google Play ürünü bulunamadı veya henüz yayınlanmadı."
                return@queryProductDetailsAsync
            }
            val details = detailsResult.productDetailsList.firstOrNull()
            val offer = details?.subscriptionOfferDetails?.firstOrNull()
            if (details == null || offer == null) {
                productAvailable = false
                displayPrice = "Abonelik ürünü yapılandırılmamış"
                statusMessage = "Play Console'da ${PRO_PRODUCT_ID} abonelik ürünü ve etkin bir teklif oluşturulmalı."
                return@queryProductDetailsAsync
            }
            productDetails = details
            offerToken = offer.offerToken
            displayPrice = offer.pricingPhases.pricingPhaseList.lastOrNull()?.formattedPrice ?: "Fiyat mevcut"
            productAvailable = true
            statusMessage = "Google Play aboneliği satın almaya hazır."
        }
    }

    fun launchPurchase() {
        val details = productDetails
        val token = offerToken
        if (details == null || token.isNullOrBlank()) {
            statusMessage = "Satın alma ürünü henüz hazır değil."
            return
        }
        scope.launch {
            try {
                val accountHash = repository.obfuscatedAccountId()
                val item = BillingFlowParams.ProductDetailsParams.newBuilder()
                    .setProductDetails(details)
                    .setOfferToken(token)
                    .build()
                val params = BillingFlowParams.newBuilder()
                    .setProductDetailsParamsList(listOf(item))
                    .setObfuscatedAccountId(accountHash)
                    .build()
                val result = billingClient.launchBillingFlow(activity, params)
                if (result.responseCode != BillingClient.BillingResponseCode.OK &&
                    result.responseCode != BillingClient.BillingResponseCode.USER_CANCELED
                ) {
                    statusMessage = "Satın alma başlatılamadı: ${result.debugMessage}"
                }
            } catch (error: Exception) {
                statusMessage = error.message ?: "Satın alma başlatılamadı."
            }
        }
    }

    fun restorePurchases() {
        if (!billingClient.isReady) {
            connect()
            return
        }
        billingClient.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        ) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                processPurchases(purchases)
            } else {
                statusMessage = "Satın almalar geri yüklenemedi: ${result.debugMessage}"
            }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> processPurchases(purchases.orEmpty())
            BillingClient.BillingResponseCode.USER_CANCELED -> statusMessage = "Satın alma iptal edildi."
            else -> statusMessage = "Google Play satın alma hatası: ${result.debugMessage}"
        }
    }

    private fun processPurchases(purchases: List<Purchase>) {
        val matching = purchases.filter {
            PRO_PRODUCT_ID in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED
        }
        if (matching.isEmpty()) {
            statusMessage = "Etkin bir ProfitLens Pro satın alması bulunamadı."
            return
        }
        matching.forEach { purchase ->
            scope.launch {
                busy = true
                try {
                    val accountHash = repository.obfuscatedAccountId()
                    val verified = repository.verifyGooglePlayPurchase(
                        purchase.purchaseToken,
                        PRO_PRODUCT_ID,
                        accountHash
                    )
                    if (!purchase.isAcknowledged) {
                        val acknowledge = AcknowledgePurchaseParams.newBuilder()
                            .setPurchaseToken(purchase.purchaseToken)
                            .build()
                        billingClient.acknowledgePurchase(acknowledge) { ackResult ->
                            if (ackResult.responseCode == BillingClient.BillingResponseCode.OK) {
                                statusMessage = "Pro aboneliğiniz doğrulandı ve etkinleştirildi."
                            } else {
                                statusMessage = "Pro doğrulandı; satın alma onayı tekrar denenmeli."
                            }
                        }
                    } else {
                        statusMessage = "Pro aboneliğiniz doğrulandı."
                    }
                    onEntitlementUpdated(verified)
                } catch (error: Exception) {
                    statusMessage = error.message ?: "Satın alma sunucu tarafından doğrulanamadı."
                } finally {
                    busy = false
                }
            }
        }
    }

    fun close() {
        billingClient.endConnection()
    }
}

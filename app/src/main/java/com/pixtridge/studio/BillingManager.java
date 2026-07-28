package com.pixtridge.studio;

import android.app.Activity;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.PurchasesUpdatedListener;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;

import java.util.Collections;
import java.util.List;

final class BillingManager implements PurchasesUpdatedListener {
    static final String PRO_PRODUCT_ID = "pixtridge_pro";

    interface Listener {
        /** A null message means a silent entitlement refresh. */
        void onBillingChanged(boolean pro, String message);
    }

    private final Activity activity;
    private final Listener listener;
    private final BillingClient client;
    private ProductDetails proDetails;
    private boolean pro;
    private boolean entitlementKnown;

    BillingManager(Activity activity, Listener listener) {
        this.activity = activity;
        this.listener = listener;
        client = BillingClient.newBuilder(activity)
                .setListener(this)
                .enablePendingPurchases(PendingPurchasesParams.newBuilder()
                        .enableOneTimeProducts().build())
                .build();
    }

    void connect() {
        if (client.isReady()) {
            restore();
            return;
        }
        client.startConnection(new BillingClientStateListener() {
            @Override public void onBillingSetupFinished(BillingResult result) {
                if (result.getResponseCode() == BillingClient.BillingResponseCode.OK) {
                    restore();
                    queryProduct();
                } else {
                    listener.onBillingChanged(pro, "Play Billing unavailable");
                }
            }

            @Override public void onBillingServiceDisconnected() {
                // BillingClient reconnects when the user explicitly opens Pro again.
                listener.onBillingChanged(pro, null);
            }
        });
    }

    boolean isPro() {
        return pro;
    }

    void purchase() {
        if (pro) {
            listener.onBillingChanged(true, "Pro is already active");
            return;
        }
        if (!client.isReady()) {
            connect();
            listener.onBillingChanged(false, "Connecting to Google Play…");
            return;
        }
        if (proDetails == null) {
            queryProduct();
            listener.onBillingChanged(false, "Pro product is not available yet");
            return;
        }
        List<ProductDetails.OneTimePurchaseOfferDetails> offers =
                proDetails.getOneTimePurchaseOfferDetailsList();
        if (offers == null || offers.isEmpty()) {
            listener.onBillingChanged(false, "Pro has no eligible purchase offer");
            return;
        }
        BillingFlowParams.ProductDetailsParams details =
                BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(proDetails)
                        .setOfferToken(offers.get(0).getOfferToken())
                        .build();
        BillingResult result = client.launchBillingFlow(activity,
                BillingFlowParams.newBuilder()
                        .setProductDetailsParamsList(Collections.singletonList(details))
                        .build());
        if (result.getResponseCode() != BillingClient.BillingResponseCode.OK) {
            listener.onBillingChanged(false, usefulMessage(result, "Could not open Google Play"));
        }
    }

    private void queryProduct() {
        QueryProductDetailsParams.Product product = QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRO_PRODUCT_ID)
                .setProductType(BillingClient.ProductType.INAPP)
                .build();
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder()
                .setProductList(Collections.singletonList(product)).build(), (result, details) -> {
            if (result.getResponseCode() != BillingClient.BillingResponseCode.OK) {
                proDetails = null;
                return;
            }
            List<ProductDetails> products = details.getProductDetailsList();
            proDetails = products.isEmpty() ? null : products.get(0);
        });
    }

    void restore() {
        if (!client.isReady()) return;
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP).build(), (result, purchases) -> {
            if (result.getResponseCode() == BillingClient.BillingResponseCode.OK) {
                process(purchases);
            } else {
                listener.onBillingChanged(pro, usefulMessage(result, "Could not restore purchases"));
            }
        });
    }

    @Override public void onPurchasesUpdated(BillingResult result, List<Purchase> purchases) {
        if (result.getResponseCode() == BillingClient.BillingResponseCode.OK && purchases != null) {
            process(purchases);
        } else if (result.getResponseCode() != BillingClient.BillingResponseCode.USER_CANCELED) {
            listener.onBillingChanged(pro, usefulMessage(result, "Purchase did not complete"));
        }
    }

    private void process(List<Purchase> purchases) {
        boolean owned = false;
        for (Purchase purchase : purchases) {
            if (!purchase.getProducts().contains(PRO_PRODUCT_ID)
                    || purchase.getPurchaseState() != Purchase.PurchaseState.PURCHASED) continue;
            owned = true;
            if (!purchase.isAcknowledged()) {
                client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder()
                        .setPurchaseToken(purchase.getPurchaseToken()).build(), result -> {
                    if (result.getResponseCode() != BillingClient.BillingResponseCode.OK) {
                        listener.onBillingChanged(true,
                                "Pro is active; purchase acknowledgement will retry");
                    }
                });
            }
        }
        boolean changed = entitlementKnown && pro != owned;
        pro = owned;
        entitlementKnown = true;
        listener.onBillingChanged(pro, changed ? (pro ? "Pro activated" : "Pro is no longer active") : null);
    }

    private String usefulMessage(BillingResult result, String fallback) {
        String debug = result.getDebugMessage();
        return debug == null || debug.trim().isEmpty() ? fallback : debug;
    }

    void close() {
        client.endConnection();
    }
}

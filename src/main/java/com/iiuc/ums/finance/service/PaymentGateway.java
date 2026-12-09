package com.iiuc.ums.finance.service;

import java.math.BigDecimal;

/**
 * Extension point for a verified online payment gateway (e.g. SSLCommerz, bKash PGW).
 * <p>
 * Not implemented yet: payments are verified manually by finance staff. A future implementation must
 * confirm the transaction SERVER-TO-SERVER with the gateway (validation API / signed IPN callback)
 * before calling {@link FinanceService#confirmVerifiedPayment}. A redirect or a browser request alone
 * must never mark a payment as successful.
 */
public interface PaymentGateway {

    /** Gateway name shown to users, e.g. "SSLCommerz". */
    String name();

    /** Starts a payment and returns the URL to redirect the student to. */
    String initiate(Long invoiceId, BigDecimal amount, String reference);

    /** Asks the gateway (server-to-server) whether the transaction really succeeded for this amount. */
    boolean verifyWithGateway(String reference, BigDecimal expectedAmount);
}

package com.solance.assessment.service;

import com.solance.assessment.api.model.FeeQuoteResponse;
import com.solance.assessment.exception.ErrorCode;
import com.solance.assessment.exception.PaymentException;
import java.time.Instant;
import org.springframework.stereotype.Service;

/**
 * Calculates payment fees for domestic and cross-currency (FX) payments.
 *
 * <h3>Domestic payments (same currency or toCurrency is null/blank):</h3>
 *
 * <ul>
 *   <li>Flat fee: {@value #FLAT_FEE_MINOR_UNITS} minor units (e.g., 5.00 EUR)
 *   <li>Total = amount + flat fee
 * </ul>
 *
 * <h3>FX payments (different source and target currencies):</h3>
 *
 * <ul>
 *   <li>Percentage-based fee: {@value #FX_FEE_PERCENTAGE}% of the amount
 *   <li>Exchange rate fetched from {@link FxRateProvider}
 *   <li>Converted amount = amount x rate (rounded)
 *   <li>Rate valid for {@value #RATE_VALID_FOR_SECONDS} seconds
 * </ul>
 */
@Service
public class FeeCalculationService {

  static final long FLAT_FEE_MINOR_UNITS = 500L;
  static final double FX_FEE_PERCENTAGE = 0.22;
  static final int RATE_VALID_FOR_SECONDS = 45;

  private final FxRateProvider fxRateProvider;

  public FeeCalculationService(FxRateProvider fxRateProvider) {
    this.fxRateProvider = fxRateProvider;
  }

  /**
   * Calculate fees for a payment.
   *
   * @param amount payment amount in minor units (must be positive)
   * @param fromCurrency source currency code (e.g., "EUR")
   * @param toCurrency target currency code — null or blank for domestic payments
   * @return fee calculation result
   * @throws com.solance.assessment.exception.PaymentException with INVALID_AMOUNT if amount is not
   *     positive or causes arithmetic overflow
   * @throws com.solance.assessment.exception.PaymentException with INVALID_CURRENCY if the FX
   *     currency pair is not supported
   */
  public FeeQuoteResponse calculateFee(long amount, String fromCurrency, String toCurrency) {
    if (amount <= 0) {
      throw new PaymentException(ErrorCode.INVALID_AMOUNT, "Amount must be greater than zero");
    }
    if (fromCurrency == null || fromCurrency.trim().isEmpty()) {
      throw new PaymentException(ErrorCode.INVALID_CURRENCY, "Source currency is required");
    }

    String normalizedFrom = fromCurrency.trim().toUpperCase();
    boolean domestic = toCurrency == null
        || toCurrency.trim().isEmpty()
        || normalizedFrom.equals(toCurrency.trim().toUpperCase());

    long feeAmount = domestic
        ? FLAT_FEE_MINOR_UNITS
        : Math.round(amount * FX_FEE_PERCENTAGE / 100.0);

    long totalAmount;
    try {
      totalAmount = Math.addExact(amount, feeAmount);
    } catch (ArithmeticException ex) {
      throw new PaymentException(ErrorCode.INVALID_AMOUNT, "Amount overflow while calculating total");
    }

    if (domestic) {
      return FeeQuoteResponse.builder().feeAmount(feeAmount).totalAmount(totalAmount).build();
    }

    String normalizedTo = toCurrency.trim().toUpperCase();
    Double exchangeRate = fxRateProvider
        .getRate(normalizedFrom, normalizedTo)
        .orElseThrow(
            () ->
                new PaymentException(
                    ErrorCode.INVALID_CURRENCY,
                    "Unsupported FX currency pair: " + normalizedFrom + "->" + normalizedTo));

    long convertedAmount = Math.round(amount * exchangeRate);

    return FeeQuoteResponse.builder()
        .feeAmount(feeAmount)
        .totalAmount(totalAmount)
        .convertedAmount(convertedAmount)
        .toCurrency(normalizedTo)
        .exchangeRate(exchangeRate)
        .feePercentage(FX_FEE_PERCENTAGE)
        .rateValidForSeconds(RATE_VALID_FOR_SECONDS)
        .rateRefreshedAt(Instant.now())
        .build();
  }
}

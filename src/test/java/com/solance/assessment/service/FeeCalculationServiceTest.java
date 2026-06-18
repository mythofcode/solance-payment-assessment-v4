package com.solance.assessment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.offset;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.solance.assessment.api.model.FeeQuoteResponse;
import com.solance.assessment.exception.ErrorCode;
import com.solance.assessment.exception.PaymentException;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class FeeCalculationServiceTest {

  private FeeCalculationService feeCalculationService;
  private FxRateProvider fxRateProvider;

  @BeforeEach
  void setUp() {
    fxRateProvider = mock(FxRateProvider.class);
    feeCalculationService = new FeeCalculationService(fxRateProvider);
  }

  @Nested
  @DisplayName("Domestic payments (same currency)")
  class DomesticPayments {

    @Test
    @DisplayName("should apply flat fee of 500 minor units")
    void shouldApplyFlatFee() {
      FeeQuoteResponse response = feeCalculationService.calculateFee(10000, "EUR", null);

      assertThat(response.getFeeAmount()).isEqualTo(500);
      assertThat(response.getTotalAmount()).isEqualTo(10500);
      assertThat(response.getConvertedAmount()).isNull();
      assertThat(response.getExchangeRate()).isNull();
      assertThat(response.getFeePercentage()).isNull();
      assertThat(response.getRateValidForSeconds()).isNull();
      assertThat(response.getRateRefreshedAt()).isNull();
      assertThat(response.getToCurrency()).isNull();
    }

    @Test
    @DisplayName("should treat blank toCurrency as domestic")
    void shouldTreatBlankToCurrencyAsDomestic() {
      FeeQuoteResponse response = feeCalculationService.calculateFee(10000, "EUR", "");

      assertThat(response.getFeeAmount()).isEqualTo(500);
      assertThat(response.getTotalAmount()).isEqualTo(10500);
      assertDomesticAttributesAreNull(response);
    }

    @Test
    @DisplayName("should treat same fromCurrency and toCurrency as domestic")
    void shouldTreatSameCurrencyAsDomestic() {
      FeeQuoteResponse response = feeCalculationService.calculateFee(10000, "EUR", "EUR");

      assertThat(response.getFeeAmount()).isEqualTo(500);
      assertThat(response.getTotalAmount()).isEqualTo(10500);
      assertDomesticAttributesAreNull(response);
    }
  }

  private void assertDomesticAttributesAreNull(FeeQuoteResponse response) {
      assertThat(response.getConvertedAmount()).isNull();
      assertThat(response.getExchangeRate()).isNull();
      assertThat(response.getFeePercentage()).isNull();
      assertThat(response.getRateValidForSeconds()).isNull();
      assertThat(response.getRateRefreshedAt()).isNull();
      assertThat(response.getToCurrency()).isNull();
  }

  @Nested
  @DisplayName("FX payments (cross-currency)")
  class FxPayments {

    @Test
    @DisplayName("should calculate percentage-based fee for FX payments")
    void shouldCalculatePercentageFee() {
      when(fxRateProvider.getRate("EUR", "GBP")).thenReturn(Optional.of(0.856));

      FeeQuoteResponse response = feeCalculationService.calculateFee(100000, "EUR", "GBP");

      assertThat(response.getFeeAmount()).isEqualTo(220);
      assertThat(response.getTotalAmount()).isEqualTo(100220);
      assertThat(response.getConvertedAmount()).isEqualTo(85600);
      assertThat(response.getExchangeRate()).isCloseTo(0.856, offset(1e-9));
      assertThat(response.getFeePercentage()).isCloseTo(0.22, offset(1e-9));
      assertThat(response.getToCurrency()).isEqualTo("GBP");
    }

    @Test
    @DisplayName("should include rate validity of 45 seconds")
    void shouldIncludeRateValidity() {
      when(fxRateProvider.getRate("EUR", "GBP")).thenReturn(Optional.of(0.856));
      Instant before = Instant.now();

      FeeQuoteResponse response = feeCalculationService.calculateFee(100000, "EUR", "GBP");

      assertThat(response.getRateValidForSeconds()).isEqualTo(45);
      assertThat(response.getRateRefreshedAt()).isNotNull().isAfterOrEqualTo(before);
    }

    @Test
    @DisplayName("should populate toCurrency in response")
    void shouldPopulateToCurrency() {
      when(fxRateProvider.getRate("EUR", "GBP")).thenReturn(Optional.of(0.856));

      FeeQuoteResponse response = feeCalculationService.calculateFee(100000, "EUR", "GBP");

      assertThat(response.getToCurrency()).isEqualTo("GBP");
    }
  }

  @Nested
  @DisplayName("Error handling")
  class ErrorHandling {

    @Test
    @DisplayName("should reject zero amount")
    void shouldRejectZeroAmount() {
      assertThatThrownBy(() -> feeCalculationService.calculateFee(0, "EUR", "GBP"))
          .isInstanceOf(PaymentException.class)
          .satisfies(ex -> assertThat(((PaymentException) ex).getErrorCode())
              .isEqualTo(ErrorCode.INVALID_AMOUNT));
    }

    @Test
    @DisplayName("should reject negative amount")
    void shouldRejectNegativeAmount() {
      assertThatThrownBy(() -> feeCalculationService.calculateFee(-100, "EUR", "GBP"))
          .isInstanceOf(PaymentException.class)
          .satisfies(ex -> assertThat(((PaymentException) ex).getErrorCode())
              .isEqualTo(ErrorCode.INVALID_AMOUNT));
    }

    @Test
    @DisplayName("should throw when FX currency pair is not supported")
    void shouldThrowForUnsupportedCurrencyPair() {
      when(fxRateProvider.getRate("EUR", "GBP")).thenReturn(Optional.empty());

      assertThatThrownBy(() -> feeCalculationService.calculateFee(100000, "EUR", "GBP"))
          .isInstanceOf(PaymentException.class)
          .satisfies(ex -> assertThat(((PaymentException) ex).getErrorCode())
              .isEqualTo(ErrorCode.INVALID_CURRENCY));
    }
  }
}

package com.solance.assessment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solance.assessment.domain.SupportedCurrency;
import com.solance.assessment.domain.Transaction;
import com.solance.assessment.domain.TransactionStatus;
import com.solance.assessment.exception.ErrorCode;
import com.solance.assessment.exception.PaymentException;
import com.solance.assessment.repository.TransactionRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TransactionServiceTest {

  private TransactionRepository transactionRepository;
  private TransactionService transactionService;

  @BeforeEach
  void setUp() {
    transactionRepository = new TransactionRepository();
    transactionService = new TransactionService(transactionRepository);
  }

  private UUID createTransactionWithStatus(TransactionStatus status) {
    UUID id = UUID.randomUUID();
    Transaction tx =
        Transaction.builder()
            .id(id)
            .clientId(UUID.randomUUID())
            .paymentInstrumentId(UUID.randomUUID())
            .amount(BigDecimal.ZERO)
            .currency(SupportedCurrency.EUR)
            .status(status)
            .createdAt(Instant.now())
            .build();
    transactionRepository.save(tx);
    return id;
  }

  @Test
  void progress_validTransition_updatesStatusAndTimestamp() {
    UUID id = createTransactionWithStatus(TransactionStatus.PENDING_APPROVAL);

    Transaction updated = transactionService.progressTransaction(id, TransactionStatus.SUBMITTED);

    assertThat(updated.getStatus()).isEqualTo(TransactionStatus.SUBMITTED);
    assertThat(updated.getUpdatedAt()).isNotNull();
  }

  @Test
  void progress_invalidTransition_throwsInvalidStatusTransition() {
    UUID id = createTransactionWithStatus(TransactionStatus.PENDING_APPROVAL);

    assertThatThrownBy(() -> transactionService.progressTransaction(id, TransactionStatus.PROCESSING))
        .isInstanceOf(PaymentException.class)
        .satisfies(
            ex ->
                assertThat(((PaymentException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_STATUS_TRANSITION));
  }

  @Test
  void progress_nonExistentTransaction_throwsNotFound() {
    assertThatThrownBy(() -> transactionService.progressTransaction(UUID.randomUUID(), TransactionStatus.SUBMITTED))
        .isInstanceOf(PaymentException.class)
        .satisfies(
            ex -> assertThat(((PaymentException) ex).getErrorCode()).isEqualTo(ErrorCode.TRANSACTION_NOT_FOUND));
  }

  @Test
  void progress_processingToCompleted_isAllowed() {
    UUID id = createTransactionWithStatus(TransactionStatus.PROCESSING);

    Transaction updated = transactionService.progressTransaction(id, TransactionStatus.COMPLETED);

    assertThat(updated.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
  }

  @Test
  void progress_pendingApprovalToCancelled_isAllowed() {
    UUID id = createTransactionWithStatus(TransactionStatus.PENDING_APPROVAL);

    Transaction updated = transactionService.progressTransaction(id, TransactionStatus.CANCELLED);

    assertThat(updated.getStatus()).isEqualTo(TransactionStatus.CANCELLED);
  }

  @Test
  void progress_submittedToProcessing_isAllowed() {
    UUID id = createTransactionWithStatus(TransactionStatus.SUBMITTED);

    Transaction updated = transactionService.progressTransaction(id, TransactionStatus.PROCESSING);

    assertThat(updated.getStatus()).isEqualTo(TransactionStatus.PROCESSING);
  }

  @Test
  void progress_processingToFailed_isAllowed() {
    UUID id = createTransactionWithStatus(TransactionStatus.PROCESSING);

    Transaction updated = transactionService.progressTransaction(id, TransactionStatus.FAILED);

    assertThat(updated.getStatus()).isEqualTo(TransactionStatus.FAILED);
  }

  @Test
  void reject_allInvalidTransitions() {
    for (TransactionStatus from : TransactionStatus.values()) {
      UUID id = createTransactionWithStatus(from);
      for (TransactionStatus to : TransactionStatus.values()) {
        if (isAllowedTransition(from, to)) {
          continue;
        }

        assertThatThrownBy(() -> transactionService.progressTransaction(id, to))
            .isInstanceOf(PaymentException.class)
            .satisfies(
                ex ->
                    assertThat(((PaymentException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.INVALID_STATUS_TRANSITION));
      }
    }
  }

  private boolean isAllowedTransition(TransactionStatus from, TransactionStatus to) {
    return switch (from) {
      case PENDING_APPROVAL -> (to == TransactionStatus.SUBMITTED || to == TransactionStatus.CANCELLED);
      case SUBMITTED -> (to == TransactionStatus.PROCESSING);
      case PROCESSING -> (to == TransactionStatus.COMPLETED || to == TransactionStatus.FAILED);
      default -> false;
    };
  }
}

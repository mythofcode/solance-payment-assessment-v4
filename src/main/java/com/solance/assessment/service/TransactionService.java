package com.solance.assessment.service;

import com.solance.assessment.domain.Transaction;
import com.solance.assessment.domain.TransactionStatus;
import com.solance.assessment.exception.ErrorCode;
import com.solance.assessment.exception.PaymentException;
import com.solance.assessment.repository.TransactionRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.Set;

@Service
public class TransactionService {

  private final TransactionRepository transactionRepository;

  public TransactionService(TransactionRepository transactionRepository) {
    this.transactionRepository = transactionRepository;
  }

  public Optional<Transaction> getTransaction(UUID transactionId) {
    return transactionRepository.findById(transactionId);
  }

  public List<Transaction> getTransactionsByClientId(UUID clientId) {
    return transactionRepository.findByClientId(clientId);
  }

  /**
   * Progress a transaction to a new status.
   *
   * <p>Valid transitions:
   *
   * <ul>
   *   <li>PENDING_APPROVAL -> SUBMITTED
   *   <li>PENDING_APPROVAL -> CANCELLED
   *   <li>SUBMITTED -> PROCESSING
   *   <li>PROCESSING -> COMPLETED
   *   <li>PROCESSING -> FAILED
   * </ul>
   *
   * @param transactionId the transaction to update
   * @param newStatus the target status
   * @return the updated transaction
   * @throws PaymentException with TRANSACTION_NOT_FOUND if the transaction does not exist
   * @throws PaymentException with INVALID_STATUS_TRANSITION if the transition is not allowed
   */
  public Transaction progressTransaction(UUID transactionId, TransactionStatus newStatus) {
    Transaction tx =
        transactionRepository
            .findById(transactionId)
            .orElseThrow(
                () -> new PaymentException(ErrorCode.TRANSACTION_NOT_FOUND, "Transaction not found"));

    TransactionStatus current = tx.getStatus();

    if (!isPermittedTransition(current, newStatus)) {
      throw new PaymentException(
          ErrorCode.INVALID_STATUS_TRANSITION,
          "Invalid status transition: " + current + " -> " + newStatus);
    }

    tx.setStatus(newStatus);
    tx.setUpdatedAt(Instant.now());
    transactionRepository.save(tx);
    return tx;
  }

  private boolean isPermittedTransition(TransactionStatus from, TransactionStatus to) {
    return switch (from) {
      case PENDING_APPROVAL -> (to == TransactionStatus.SUBMITTED || to == TransactionStatus.CANCELLED);
      case SUBMITTED -> (to == TransactionStatus.PROCESSING);
      case PROCESSING -> (to == TransactionStatus.COMPLETED || to == TransactionStatus.FAILED);
      default -> false;
    };
  }
}

package org.training.transactions.service.implementation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.training.transactions.exception.AccountStatusException;
import org.training.transactions.exception.InsufficientBalance;
import org.training.transactions.exception.ResourceNotFound;
import org.training.transactions.external.AccountService;
import org.training.transactions.model.TransactionStatus;
import org.training.transactions.model.TransactionType;
import org.training.transactions.model.dto.TransactionDto;
import org.training.transactions.model.entity.Transaction;
import org.training.transactions.model.external.Account;
import org.training.transactions.model.response.Response;
import org.training.transactions.model.response.TransactionRequest;
import org.training.transactions.repository.TransactionRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransactionServiceImplTest {

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private AccountService accountService;

    @InjectMocks
    private TransactionServiceImpl transactionService;

    private static final String ACCOUNT_NUMBER = "0600140000001";
    private static final String OK_STATUS = "OK";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(transactionService, "ok", OK_STATUS);
    }

    private Account createActiveAccount(BigDecimal balance) {
        return Account.builder()
                .accountId(1L)
                .accountNumber(ACCOUNT_NUMBER)
                .accountType("SAVINGS_ACCOUNT")
                .accountStatus("ACTIVE")
                .availableBalance(balance)
                .userId(1L)
                .build();
    }

    private TransactionDto createTransactionDto(String transactionType, BigDecimal amount) {
        return TransactionDto.builder()
                .accountId(ACCOUNT_NUMBER)
                .transactionType(transactionType)
                .amount(amount)
                .description("Test transaction")
                .build();
    }

    private Transaction createTransaction(TransactionType type, BigDecimal amount, String referenceId) {
        return Transaction.builder()
                .transactionId(1L)
                .referenceId(referenceId)
                .accountId(ACCOUNT_NUMBER)
                .transactionType(type)
                .amount(amount)
                .transactionDate(LocalDateTime.now())
                .status(TransactionStatus.COMPLETED)
                .comments("Test transaction")
                .build();
    }

    @Nested
    @DisplayName("Add Transaction - Deposit Tests")
    class DepositTests {

        @Test
        @DisplayName("Should successfully process a deposit transaction")
        void addTransaction_DepositSuccess() {
            Account account = createActiveAccount(BigDecimal.valueOf(1000));
            TransactionDto transactionDto = createTransactionDto("DEPOSIT", BigDecimal.valueOf(500));

            when(accountService.readByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(account));
            when(transactionRepository.save(any(Transaction.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            Response response = transactionService.addTransaction(transactionDto);

            assertNotNull(response);
            assertEquals(OK_STATUS, response.getResponseCode());
            assertEquals("Transaction completed successfully", response.getMessage());

            ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
            verify(accountService).updateAccount(eq(ACCOUNT_NUMBER), accountCaptor.capture());
            assertEquals(BigDecimal.valueOf(1500), accountCaptor.getValue().getAvailableBalance());

            ArgumentCaptor<Transaction> transactionCaptor = ArgumentCaptor.forClass(Transaction.class);
            verify(transactionRepository).save(transactionCaptor.capture());
            Transaction savedTransaction = transactionCaptor.getValue();
            assertEquals(TransactionType.DEPOSIT, savedTransaction.getTransactionType());
            assertEquals(TransactionStatus.COMPLETED, savedTransaction.getStatus());
            assertNotNull(savedTransaction.getReferenceId());
        }

        @Test
        @DisplayName("Should successfully deposit to account with zero balance")
        void addTransaction_DepositToZeroBalance() {
            Account account = createActiveAccount(BigDecimal.ZERO);
            TransactionDto transactionDto = createTransactionDto("DEPOSIT", BigDecimal.valueOf(1000));

            when(accountService.readByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(account));
            when(transactionRepository.save(any(Transaction.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            Response response = transactionService.addTransaction(transactionDto);

            assertNotNull(response);
            assertEquals(OK_STATUS, response.getResponseCode());

            ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
            verify(accountService).updateAccount(eq(ACCOUNT_NUMBER), accountCaptor.capture());
            assertEquals(BigDecimal.valueOf(1000), accountCaptor.getValue().getAvailableBalance());
        }

        @Test
        @DisplayName("Should successfully deposit small amount")
        void addTransaction_DepositSmallAmount() {
            Account account = createActiveAccount(BigDecimal.valueOf(1000));
            TransactionDto transactionDto = createTransactionDto("DEPOSIT", BigDecimal.valueOf(0.01));

            when(accountService.readByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(account));
            when(transactionRepository.save(any(Transaction.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            Response response = transactionService.addTransaction(transactionDto);

            assertNotNull(response);
            assertEquals(OK_STATUS, response.getResponseCode());

            ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
            verify(accountService).updateAccount(eq(ACCOUNT_NUMBER), accountCaptor.capture());
            assertEquals(BigDecimal.valueOf(1000.01), accountCaptor.getValue().getAvailableBalance());
        }

        @Test
        @DisplayName("Should successfully deposit large amount")
        void addTransaction_DepositLargeAmount() {
            Account account = createActiveAccount(BigDecimal.valueOf(1000));
            TransactionDto transactionDto = createTransactionDto("DEPOSIT", BigDecimal.valueOf(1000000));

            when(accountService.readByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(account));
            when(transactionRepository.save(any(Transaction.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            Response response = transactionService.addTransaction(transactionDto);

            assertNotNull(response);
            assertEquals(OK_STATUS, response.getResponseCode());

            ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
            verify(accountService).updateAccount(eq(ACCOUNT_NUMBER), accountCaptor.capture());
            assertEquals(BigDecimal.valueOf(1001000), accountCaptor.getValue().getAvailableBalance());
        }
    }

    @Nested
    @DisplayName("Add Transaction - Withdrawal Tests")
    class WithdrawalTests {

        @Test
        @DisplayName("Should successfully process a withdrawal transaction")
        void addTransaction_WithdrawalSuccess() {
            Account account = createActiveAccount(BigDecimal.valueOf(1000));
            TransactionDto transactionDto = createTransactionDto("WITHDRAWAL", BigDecimal.valueOf(500));

            when(accountService.readByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(account));
            when(transactionRepository.save(any(Transaction.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            Response response = transactionService.addTransaction(transactionDto);

            assertNotNull(response);
            assertEquals(OK_STATUS, response.getResponseCode());
            assertEquals("Transaction completed successfully", response.getMessage());

            ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
            verify(accountService).updateAccount(eq(ACCOUNT_NUMBER), accountCaptor.capture());
            assertEquals(BigDecimal.valueOf(500), accountCaptor.getValue().getAvailableBalance());

            ArgumentCaptor<Transaction> transactionCaptor = ArgumentCaptor.forClass(Transaction.class);
            verify(transactionRepository).save(transactionCaptor.capture());
            Transaction savedTransaction = transactionCaptor.getValue();
            assertEquals(TransactionType.WITHDRAWAL, savedTransaction.getTransactionType());
            assertEquals(BigDecimal.valueOf(500).negate(), savedTransaction.getAmount());
            assertEquals(TransactionStatus.COMPLETED, savedTransaction.getStatus());
        }

        @Test
        @DisplayName("Should throw ResourceNotFound when account is not found")
        void addTransaction_AccountNotFound() {
            TransactionDto transactionDto = createTransactionDto("WITHDRAWAL", BigDecimal.valueOf(500));

            when(accountService.readByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(null));

            ResourceNotFound exception = assertThrows(ResourceNotFound.class,
                    () -> transactionService.addTransaction(transactionDto));

            assertEquals("Requested account not found on the server", exception.getErrorCode());
            verify(transactionRepository, never()).save(any(Transaction.class));
            verify(accountService, never()).updateAccount(anyString(), any(Account.class));
        }

        @Test
        @DisplayName("Should throw AccountStatusException when account is not ACTIVE for withdrawal")
        void addTransaction_WithdrawalAccountNotActive() {
            Account account = createActiveAccount(BigDecimal.valueOf(1000));
            account.setAccountStatus("PENDING");
            TransactionDto transactionDto = createTransactionDto("WITHDRAWAL", BigDecimal.valueOf(500));

            when(accountService.readByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(account));

            AccountStatusException exception = assertThrows(AccountStatusException.class,
                    () -> transactionService.addTransaction(transactionDto));

            assertEquals("account is inactive or closed", exception.getErrorCode());
            verify(transactionRepository, never()).save(any(Transaction.class));
            verify(accountService, never()).updateAccount(anyString(), any(Account.class));
        }

        @Test
        @DisplayName("Should throw AccountStatusException when account is BLOCKED for withdrawal")
        void addTransaction_WithdrawalAccountBlocked() {
            Account account = createActiveAccount(BigDecimal.valueOf(1000));
            account.setAccountStatus("BLOCKED");
            TransactionDto transactionDto = createTransactionDto("WITHDRAWAL", BigDecimal.valueOf(500));

            when(accountService.readByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(account));

            AccountStatusException exception = assertThrows(AccountStatusException.class,
                    () -> transactionService.addTransaction(transactionDto));

            assertEquals("account is inactive or closed", exception.getErrorCode());
            verify(transactionRepository, never()).save(any(Transaction.class));
        }

        @Test
        @DisplayName("Should throw AccountStatusException when account is CLOSED for withdrawal")
        void addTransaction_WithdrawalAccountClosed() {
            Account account = createActiveAccount(BigDecimal.valueOf(1000));
            account.setAccountStatus("CLOSED");
            TransactionDto transactionDto = createTransactionDto("WITHDRAWAL", BigDecimal.valueOf(500));

            when(accountService.readByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(account));

            AccountStatusException exception = assertThrows(AccountStatusException.class,
                    () -> transactionService.addTransaction(transactionDto));

            assertEquals("account is inactive or closed", exception.getErrorCode());
            verify(transactionRepository, never()).save(any(Transaction.class));
        }

        @Test
        @DisplayName("Should throw InsufficientBalance when withdrawal amount exceeds balance")
        void addTransaction_WithdrawalInsufficientBalance() {
            Account account = createActiveAccount(BigDecimal.valueOf(100));
            TransactionDto transactionDto = createTransactionDto("WITHDRAWAL", BigDecimal.valueOf(500));

            when(accountService.readByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(account));

            InsufficientBalance exception = assertThrows(InsufficientBalance.class,
                    () -> transactionService.addTransaction(transactionDto));

            assertEquals("Insufficient balance in the account", exception.getErrorCode());
            verify(transactionRepository, never()).save(any(Transaction.class));
            verify(accountService, never()).updateAccount(anyString(), any(Account.class));
        }

        @Test
        @DisplayName("Should throw InsufficientBalance when account has zero balance")
        void addTransaction_WithdrawalZeroBalance() {
            Account account = createActiveAccount(BigDecimal.ZERO);
            TransactionDto transactionDto = createTransactionDto("WITHDRAWAL", BigDecimal.valueOf(100));

            when(accountService.readByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(account));

            InsufficientBalance exception = assertThrows(InsufficientBalance.class,
                    () -> transactionService.addTransaction(transactionDto));

            assertEquals("Insufficient balance in the account", exception.getErrorCode());
            verify(transactionRepository, never()).save(any(Transaction.class));
        }

        @Test
        @DisplayName("Should successfully withdraw exact balance amount")
        void addTransaction_WithdrawalExactBalance() {
            Account account = createActiveAccount(BigDecimal.valueOf(500));
            TransactionDto transactionDto = createTransactionDto("WITHDRAWAL", BigDecimal.valueOf(500));

            when(accountService.readByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(account));
            when(transactionRepository.save(any(Transaction.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            Response response = transactionService.addTransaction(transactionDto);

            assertNotNull(response);
            assertEquals(OK_STATUS, response.getResponseCode());

            ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
            verify(accountService).updateAccount(eq(ACCOUNT_NUMBER), accountCaptor.capture());
            assertEquals(BigDecimal.ZERO, accountCaptor.getValue().getAvailableBalance());
        }
    }

    @Nested
    @DisplayName("Internal Transaction Tests")
    class InternalTransactionTests {

        @Test
        @DisplayName("Should successfully process internal transactions")
        void internalTransaction_Success() {
            String transactionReference = "test-reference-id";
            List<TransactionDto> transactionDtos = List.of(
                    TransactionDto.builder()
                            .accountId("0600140000001")
                            .transactionType("INTERNAL_TRANSFER")
                            .amount(BigDecimal.valueOf(-500))
                            .description("Debit transaction")
                            .build(),
                    TransactionDto.builder()
                            .accountId("0600140000002")
                            .transactionType("INTERNAL_TRANSFER")
                            .amount(BigDecimal.valueOf(500))
                            .description("Credit transaction")
                            .build()
            );

            when(transactionRepository.saveAll(anyList()))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            Response response = transactionService.internalTransaction(transactionDtos, transactionReference);

            assertNotNull(response);
            assertEquals(OK_STATUS, response.getResponseCode());
            assertEquals("Transaction completed successfully", response.getMessage());

            @SuppressWarnings("unchecked")
            ArgumentCaptor<List<Transaction>> transactionsCaptor = ArgumentCaptor.forClass(List.class);
            verify(transactionRepository).saveAll(transactionsCaptor.capture());

            List<Transaction> savedTransactions = transactionsCaptor.getValue();
            assertEquals(2, savedTransactions.size());

            for (Transaction transaction : savedTransactions) {
                assertEquals(TransactionType.INTERNAL_TRANSFER, transaction.getTransactionType());
                assertEquals(TransactionStatus.COMPLETED, transaction.getStatus());
                assertEquals(transactionReference, transaction.getReferenceId());
            }
        }

        @Test
        @DisplayName("Should process single internal transaction")
        void internalTransaction_SingleTransaction() {
            String transactionReference = "single-ref";
            List<TransactionDto> transactionDtos = List.of(
                    TransactionDto.builder()
                            .accountId(ACCOUNT_NUMBER)
                            .transactionType("INTERNAL_TRANSFER")
                            .amount(BigDecimal.valueOf(100))
                            .description("Single transaction")
                            .build()
            );

            when(transactionRepository.saveAll(anyList()))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            Response response = transactionService.internalTransaction(transactionDtos, transactionReference);

            assertNotNull(response);
            assertEquals(OK_STATUS, response.getResponseCode());

            @SuppressWarnings("unchecked")
            ArgumentCaptor<List<Transaction>> transactionsCaptor = ArgumentCaptor.forClass(List.class);
            verify(transactionRepository).saveAll(transactionsCaptor.capture());

            List<Transaction> savedTransactions = transactionsCaptor.getValue();
            assertEquals(1, savedTransactions.size());
            assertEquals(transactionReference, savedTransactions.get(0).getReferenceId());
        }

        @Test
        @DisplayName("Should process empty transaction list")
        void internalTransaction_EmptyList() {
            String transactionReference = "empty-ref";
            List<TransactionDto> transactionDtos = Collections.emptyList();

            when(transactionRepository.saveAll(anyList()))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            Response response = transactionService.internalTransaction(transactionDtos, transactionReference);

            assertNotNull(response);
            assertEquals(OK_STATUS, response.getResponseCode());

            verify(transactionRepository).saveAll(Collections.emptyList());
        }
    }

    @Nested
    @DisplayName("Get Transaction Tests")
    class GetTransactionTests {

        @Test
        @DisplayName("Should return transactions for valid account ID")
        void getTransaction_Success() {
            Transaction transaction1 = createTransaction(TransactionType.DEPOSIT, BigDecimal.valueOf(500), "ref-1");
            Transaction transaction2 = createTransaction(TransactionType.WITHDRAWAL, BigDecimal.valueOf(-200), "ref-2");

            when(transactionRepository.findTransactionByAccountId(ACCOUNT_NUMBER))
                    .thenReturn(List.of(transaction1, transaction2));

            List<TransactionRequest> result = transactionService.getTransaction(ACCOUNT_NUMBER);

            assertNotNull(result);
            assertEquals(2, result.size());
            assertEquals("DEPOSIT", result.get(0).getTransactionType());
            assertEquals("WITHDRAWAL", result.get(1).getTransactionType());
            assertEquals("COMPLETED", result.get(0).getTransactionStatus());
            assertEquals("COMPLETED", result.get(1).getTransactionStatus());
        }

        @Test
        @DisplayName("Should return empty list when no transactions exist")
        void getTransaction_EmptyList() {
            when(transactionRepository.findTransactionByAccountId(ACCOUNT_NUMBER))
                    .thenReturn(Collections.emptyList());

            List<TransactionRequest> result = transactionService.getTransaction(ACCOUNT_NUMBER);

            assertNotNull(result);
            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("Should return transactions with correct date mapping")
        void getTransaction_DateMapping() {
            LocalDateTime transactionDate = LocalDateTime.of(2024, 1, 15, 10, 30, 0);
            Transaction transaction = Transaction.builder()
                    .transactionId(1L)
                    .referenceId("ref-1")
                    .accountId(ACCOUNT_NUMBER)
                    .transactionType(TransactionType.DEPOSIT)
                    .amount(BigDecimal.valueOf(500))
                    .transactionDate(transactionDate)
                    .status(TransactionStatus.COMPLETED)
                    .comments("Test")
                    .build();

            when(transactionRepository.findTransactionByAccountId(ACCOUNT_NUMBER))
                    .thenReturn(List.of(transaction));

            List<TransactionRequest> result = transactionService.getTransaction(ACCOUNT_NUMBER);

            assertNotNull(result);
            assertEquals(1, result.size());
            assertEquals(transactionDate, result.get(0).getLocalDateTime());
        }
    }

    @Nested
    @DisplayName("Get Transaction By Reference Tests")
    class GetTransactionByReferenceTests {

        @Test
        @DisplayName("Should return transactions for valid reference ID")
        void getTransactionByTransactionReference_Success() {
            String referenceId = "test-reference";
            Transaction transaction1 = createTransaction(TransactionType.INTERNAL_TRANSFER, BigDecimal.valueOf(-500), referenceId);
            Transaction transaction2 = createTransaction(TransactionType.INTERNAL_TRANSFER, BigDecimal.valueOf(500), referenceId);
            transaction2.setAccountId("0600140000002");

            when(transactionRepository.findTransactionByReferenceId(referenceId))
                    .thenReturn(List.of(transaction1, transaction2));

            List<TransactionRequest> result = transactionService.getTransactionByTransactionReference(referenceId);

            assertNotNull(result);
            assertEquals(2, result.size());
            assertEquals("INTERNAL_TRANSFER", result.get(0).getTransactionType());
            assertEquals("INTERNAL_TRANSFER", result.get(1).getTransactionType());
        }

        @Test
        @DisplayName("Should return empty list when reference ID does not exist")
        void getTransactionByTransactionReference_NotFound() {
            String referenceId = "non-existent-reference";

            when(transactionRepository.findTransactionByReferenceId(referenceId))
                    .thenReturn(Collections.emptyList());

            List<TransactionRequest> result = transactionService.getTransactionByTransactionReference(referenceId);

            assertNotNull(result);
            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("Should return single transaction for reference ID")
        void getTransactionByTransactionReference_SingleTransaction() {
            String referenceId = "single-ref";
            Transaction transaction = createTransaction(TransactionType.DEPOSIT, BigDecimal.valueOf(1000), referenceId);

            when(transactionRepository.findTransactionByReferenceId(referenceId))
                    .thenReturn(List.of(transaction));

            List<TransactionRequest> result = transactionService.getTransactionByTransactionReference(referenceId);

            assertNotNull(result);
            assertEquals(1, result.size());
            assertEquals("DEPOSIT", result.get(0).getTransactionType());
            assertEquals("COMPLETED", result.get(0).getTransactionStatus());
        }
    }
}

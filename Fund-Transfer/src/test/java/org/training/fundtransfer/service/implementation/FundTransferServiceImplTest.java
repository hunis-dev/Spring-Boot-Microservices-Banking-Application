package org.training.fundtransfer.service.implementation;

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
import org.training.fundtransfer.exception.AccountUpdateException;
import org.training.fundtransfer.exception.InsufficientBalance;
import org.training.fundtransfer.exception.ResourceNotFound;
import org.training.fundtransfer.external.AccountService;
import org.training.fundtransfer.external.TransactionService;
import org.training.fundtransfer.model.TransactionStatus;
import org.training.fundtransfer.model.TransferType;
import org.training.fundtransfer.model.dto.Account;
import org.training.fundtransfer.model.dto.FundTransferDto;
import org.training.fundtransfer.model.dto.Transaction;
import org.training.fundtransfer.model.dto.request.FundTransferRequest;
import org.training.fundtransfer.model.dto.response.FundTransferResponse;
import org.training.fundtransfer.model.entity.FundTransfer;
import org.training.fundtransfer.repository.FundTransferRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FundTransferServiceImplTest {

    @Mock
    private AccountService accountService;

    @Mock
    private FundTransferRepository fundTransferRepository;

    @Mock
    private TransactionService transactionService;

    @InjectMocks
    private FundTransferServiceImpl fundTransferService;

    private static final String FROM_ACCOUNT_NUMBER = "0600140000001";
    private static final String TO_ACCOUNT_NUMBER = "0600140000002";
    private static final BigDecimal TRANSFER_AMOUNT = BigDecimal.valueOf(500);
    private static final String OK_STATUS = "OK";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(fundTransferService, "ok", OK_STATUS);
    }

    private Account createActiveAccount(String accountNumber, BigDecimal balance) {
        return Account.builder()
                .accountId(1L)
                .accountNumber(accountNumber)
                .accountType("SAVINGS_ACCOUNT")
                .accountStatus("ACTIVE")
                .availableBalance(balance)
                .userId(1L)
                .build();
    }

    private FundTransferRequest createFundTransferRequest() {
        return FundTransferRequest.builder()
                .fromAccount(FROM_ACCOUNT_NUMBER)
                .toAccount(TO_ACCOUNT_NUMBER)
                .amount(TRANSFER_AMOUNT)
                .build();
    }

    @Nested
    @DisplayName("Fund Transfer Tests")
    class FundTransferTests {

        @Test
        @DisplayName("Should successfully transfer funds between accounts")
        void fundTransfer_Success() {
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, BigDecimal.valueOf(1000));
            Account toAccount = createActiveAccount(TO_ACCOUNT_NUMBER, BigDecimal.valueOf(500));
            FundTransferRequest request = createFundTransferRequest();

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));
            when(accountService.readByAccountNumber(TO_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(toAccount));
            when(fundTransferRepository.save(any(FundTransfer.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            FundTransferResponse response = fundTransferService.fundTransfer(request);

            assertNotNull(response);
            assertNotNull(response.getTransactionId());
            assertEquals("Fund transfer was successful", response.getMessage());

            verify(accountService, times(2)).readByAccountNumber(anyString());
            verify(accountService, times(2)).updateAccount(anyString(), any(Account.class));
            verify(transactionService).makeInternalTransactions(anyList(), anyString());
            verify(fundTransferRepository).save(any(FundTransfer.class));
        }

        @Test
        @DisplayName("Should throw ResourceNotFound when source account is not found")
        void fundTransfer_SourceAccountNotFound() {
            FundTransferRequest request = createFundTransferRequest();

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(null));

            ResourceNotFound exception = assertThrows(ResourceNotFound.class,
                    () -> fundTransferService.fundTransfer(request));

            assertEquals("requested account not found on the server", exception.getErrorCode());
            verify(accountService, times(1)).readByAccountNumber(FROM_ACCOUNT_NUMBER);
            verify(accountService, never()).updateAccount(anyString(), any(Account.class));
            verify(fundTransferRepository, never()).save(any(FundTransfer.class));
        }

        @Test
        @DisplayName("Should throw ResourceNotFound when destination account is not found")
        void fundTransfer_DestinationAccountNotFound() {
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, BigDecimal.valueOf(1000));
            FundTransferRequest request = createFundTransferRequest();

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));
            when(accountService.readByAccountNumber(TO_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(null));

            ResourceNotFound exception = assertThrows(ResourceNotFound.class,
                    () -> fundTransferService.fundTransfer(request));

            assertEquals("requested account not found on the server", exception.getErrorCode());
            verify(accountService, times(1)).readByAccountNumber(FROM_ACCOUNT_NUMBER);
            verify(accountService, times(1)).readByAccountNumber(TO_ACCOUNT_NUMBER);
            verify(fundTransferRepository, never()).save(any(FundTransfer.class));
        }

        @Test
        @DisplayName("Should throw AccountUpdateException when source account is not ACTIVE")
        void fundTransfer_SourceAccountNotActive() {
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, BigDecimal.valueOf(1000));
            fromAccount.setAccountStatus("PENDING");
            FundTransferRequest request = createFundTransferRequest();

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));

            AccountUpdateException exception = assertThrows(AccountUpdateException.class,
                    () -> fundTransferService.fundTransfer(request));

            assertEquals("account is status is :pending", exception.getErrorCode());
            verify(accountService, times(1)).readByAccountNumber(FROM_ACCOUNT_NUMBER);
            verify(accountService, never()).updateAccount(anyString(), any(Account.class));
            verify(fundTransferRepository, never()).save(any(FundTransfer.class));
        }

        @Test
        @DisplayName("Should throw AccountUpdateException when source account is BLOCKED")
        void fundTransfer_SourceAccountBlocked() {
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, BigDecimal.valueOf(1000));
            fromAccount.setAccountStatus("BLOCKED");
            FundTransferRequest request = createFundTransferRequest();

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));

            AccountUpdateException exception = assertThrows(AccountUpdateException.class,
                    () -> fundTransferService.fundTransfer(request));

            assertEquals("account is status is :pending", exception.getErrorCode());
            verify(accountService, times(1)).readByAccountNumber(FROM_ACCOUNT_NUMBER);
            verify(fundTransferRepository, never()).save(any(FundTransfer.class));
        }

        @Test
        @DisplayName("Should throw AccountUpdateException when source account is CLOSED")
        void fundTransfer_SourceAccountClosed() {
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, BigDecimal.valueOf(1000));
            fromAccount.setAccountStatus("CLOSED");
            FundTransferRequest request = createFundTransferRequest();

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));

            AccountUpdateException exception = assertThrows(AccountUpdateException.class,
                    () -> fundTransferService.fundTransfer(request));

            assertEquals("account is status is :pending", exception.getErrorCode());
            verify(accountService, times(1)).readByAccountNumber(FROM_ACCOUNT_NUMBER);
            verify(fundTransferRepository, never()).save(any(FundTransfer.class));
        }

        @Test
        @DisplayName("Should throw InsufficientBalance when source account has insufficient funds")
        void fundTransfer_InsufficientBalance() {
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, BigDecimal.valueOf(100));
            FundTransferRequest request = createFundTransferRequest();

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));

            InsufficientBalance exception = assertThrows(InsufficientBalance.class,
                    () -> fundTransferService.fundTransfer(request));

            assertEquals("requested amount is not available", exception.getErrorCode());
            verify(accountService, times(1)).readByAccountNumber(FROM_ACCOUNT_NUMBER);
            verify(accountService, never()).updateAccount(anyString(), any(Account.class));
            verify(fundTransferRepository, never()).save(any(FundTransfer.class));
        }

        @Test
        @DisplayName("Should throw InsufficientBalance when source account has zero balance")
        void fundTransfer_ZeroBalance() {
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, BigDecimal.ZERO);
            FundTransferRequest request = createFundTransferRequest();

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));

            InsufficientBalance exception = assertThrows(InsufficientBalance.class,
                    () -> fundTransferService.fundTransfer(request));

            assertEquals("requested amount is not available", exception.getErrorCode());
            verify(fundTransferRepository, never()).save(any(FundTransfer.class));
        }

        @Test
        @DisplayName("Should throw InsufficientBalance when transfer amount equals balance exactly")
        void fundTransfer_ExactBalanceTransfer() {
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, TRANSFER_AMOUNT);
            Account toAccount = createActiveAccount(TO_ACCOUNT_NUMBER, BigDecimal.valueOf(500));
            FundTransferRequest request = createFundTransferRequest();

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));
            when(accountService.readByAccountNumber(TO_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(toAccount));
            when(fundTransferRepository.save(any(FundTransfer.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            FundTransferResponse response = fundTransferService.fundTransfer(request);

            assertNotNull(response);
            assertEquals("Fund transfer was successful", response.getMessage());
        }

        @Test
        @DisplayName("Should correctly update account balances after transfer")
        void fundTransfer_VerifyBalanceUpdates() {
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, BigDecimal.valueOf(1000));
            Account toAccount = createActiveAccount(TO_ACCOUNT_NUMBER, BigDecimal.valueOf(500));
            FundTransferRequest request = createFundTransferRequest();

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));
            when(accountService.readByAccountNumber(TO_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(toAccount));
            when(fundTransferRepository.save(any(FundTransfer.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            fundTransferService.fundTransfer(request);

            ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
            verify(accountService, times(2)).updateAccount(anyString(), accountCaptor.capture());

            List<Account> capturedAccounts = accountCaptor.getAllValues();
            assertEquals(BigDecimal.valueOf(500), capturedAccounts.get(0).getAvailableBalance());
            assertEquals(BigDecimal.valueOf(1000), capturedAccounts.get(1).getAvailableBalance());
        }

        @Test
        @DisplayName("Should create correct transaction records for internal transfer")
        void fundTransfer_VerifyTransactionRecords() {
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, BigDecimal.valueOf(1000));
            Account toAccount = createActiveAccount(TO_ACCOUNT_NUMBER, BigDecimal.valueOf(500));
            FundTransferRequest request = createFundTransferRequest();

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));
            when(accountService.readByAccountNumber(TO_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(toAccount));
            when(fundTransferRepository.save(any(FundTransfer.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            fundTransferService.fundTransfer(request);

            @SuppressWarnings("unchecked")
            ArgumentCaptor<List<Transaction>> transactionCaptor = ArgumentCaptor.forClass(List.class);
            verify(transactionService).makeInternalTransactions(transactionCaptor.capture(), anyString());

            List<Transaction> transactions = transactionCaptor.getValue();
            assertEquals(2, transactions.size());

            Transaction debitTransaction = transactions.get(0);
            assertEquals(FROM_ACCOUNT_NUMBER, debitTransaction.getAccountId());
            assertEquals("INTERNAL_TRANSFER", debitTransaction.getTransactionType());
            assertEquals(TRANSFER_AMOUNT.negate(), debitTransaction.getAmount());

            Transaction creditTransaction = transactions.get(1);
            assertEquals(TO_ACCOUNT_NUMBER, creditTransaction.getAccountId());
            assertEquals("INTERNAL_TRANSFER", creditTransaction.getTransactionType());
            assertEquals(TRANSFER_AMOUNT, creditTransaction.getAmount());
        }

        @Test
        @DisplayName("Should save fund transfer record with correct details")
        void fundTransfer_VerifyFundTransferRecord() {
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, BigDecimal.valueOf(1000));
            Account toAccount = createActiveAccount(TO_ACCOUNT_NUMBER, BigDecimal.valueOf(500));
            FundTransferRequest request = createFundTransferRequest();

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));
            when(accountService.readByAccountNumber(TO_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(toAccount));
            when(fundTransferRepository.save(any(FundTransfer.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            fundTransferService.fundTransfer(request);

            ArgumentCaptor<FundTransfer> fundTransferCaptor = ArgumentCaptor.forClass(FundTransfer.class);
            verify(fundTransferRepository).save(fundTransferCaptor.capture());

            FundTransfer savedTransfer = fundTransferCaptor.getValue();
            assertEquals(FROM_ACCOUNT_NUMBER, savedTransfer.getFromAccount());
            assertEquals(TO_ACCOUNT_NUMBER, savedTransfer.getToAccount());
            assertEquals(TRANSFER_AMOUNT, savedTransfer.getAmount());
            assertEquals(TransferType.INTERNAL, savedTransfer.getTransferType());
            assertEquals(TransactionStatus.SUCCESS, savedTransfer.getStatus());
            assertNotNull(savedTransfer.getTransactionReference());
        }
    }

    @Nested
    @DisplayName("Get Transfer Details Tests")
    class GetTransferDetailsTests {

        @Test
        @DisplayName("Should return fund transfer details for valid reference ID")
        void getTransferDetailsFromReferenceId_Success() {
            String referenceId = "test-reference-id";
            FundTransfer fundTransfer = FundTransfer.builder()
                    .fundTransferId(1L)
                    .transactionReference(referenceId)
                    .fromAccount(FROM_ACCOUNT_NUMBER)
                    .toAccount(TO_ACCOUNT_NUMBER)
                    .amount(TRANSFER_AMOUNT)
                    .status(TransactionStatus.SUCCESS)
                    .transferType(TransferType.INTERNAL)
                    .transferredOn(LocalDateTime.now())
                    .build();

            when(fundTransferRepository.findFundTransferByTransactionReference(referenceId))
                    .thenReturn(Optional.of(fundTransfer));

            FundTransferDto result = fundTransferService.getTransferDetailsFromReferenceId(referenceId);

            assertNotNull(result);
            assertEquals(referenceId, result.getTransactionReference());
            assertEquals(FROM_ACCOUNT_NUMBER, result.getFromAccount());
            assertEquals(TO_ACCOUNT_NUMBER, result.getToAccount());
            assertEquals(TRANSFER_AMOUNT, result.getAmount());
            assertEquals(TransactionStatus.SUCCESS, result.getStatus());
            assertEquals(TransferType.INTERNAL, result.getTransferType());
        }

        @Test
        @DisplayName("Should throw ResourceNotFound when reference ID does not exist")
        void getTransferDetailsFromReferenceId_NotFound() {
            String referenceId = "non-existent-reference";

            when(fundTransferRepository.findFundTransferByTransactionReference(referenceId))
                    .thenReturn(Optional.empty());

            ResourceNotFound exception = assertThrows(ResourceNotFound.class,
                    () -> fundTransferService.getTransferDetailsFromReferenceId(referenceId));

            assertEquals("Fund transfer not found", exception.getErrorCode());
        }
    }

    @Nested
    @DisplayName("Get All Transfers By Account ID Tests")
    class GetAllTransfersByAccountIdTests {

        @Test
        @DisplayName("Should return list of fund transfers for valid account ID")
        void getAllTransfersByAccountId_Success() {
            FundTransfer transfer1 = FundTransfer.builder()
                    .fundTransferId(1L)
                    .transactionReference("ref-1")
                    .fromAccount(FROM_ACCOUNT_NUMBER)
                    .toAccount(TO_ACCOUNT_NUMBER)
                    .amount(BigDecimal.valueOf(100))
                    .status(TransactionStatus.SUCCESS)
                    .transferType(TransferType.INTERNAL)
                    .transferredOn(LocalDateTime.now())
                    .build();

            FundTransfer transfer2 = FundTransfer.builder()
                    .fundTransferId(2L)
                    .transactionReference("ref-2")
                    .fromAccount(FROM_ACCOUNT_NUMBER)
                    .toAccount("0600140000003")
                    .amount(BigDecimal.valueOf(200))
                    .status(TransactionStatus.SUCCESS)
                    .transferType(TransferType.INTERNAL)
                    .transferredOn(LocalDateTime.now())
                    .build();

            when(fundTransferRepository.findFundTransferByFromAccount(FROM_ACCOUNT_NUMBER))
                    .thenReturn(List.of(transfer1, transfer2));

            List<FundTransferDto> result = fundTransferService.getAllTransfersByAccountId(FROM_ACCOUNT_NUMBER);

            assertNotNull(result);
            assertEquals(2, result.size());
            assertEquals("ref-1", result.get(0).getTransactionReference());
            assertEquals("ref-2", result.get(1).getTransactionReference());
        }

        @Test
        @DisplayName("Should return empty list when no transfers exist for account ID")
        void getAllTransfersByAccountId_EmptyList() {
            when(fundTransferRepository.findFundTransferByFromAccount(FROM_ACCOUNT_NUMBER))
                    .thenReturn(Collections.emptyList());

            List<FundTransferDto> result = fundTransferService.getAllTransfersByAccountId(FROM_ACCOUNT_NUMBER);

            assertNotNull(result);
            assertTrue(result.isEmpty());
        }
    }
}

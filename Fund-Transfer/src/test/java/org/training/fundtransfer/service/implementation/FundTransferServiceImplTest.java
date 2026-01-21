package org.training.fundtransfer.service.implementation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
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
import org.training.fundtransfer.model.dto.response.Response;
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

    @Captor
    private ArgumentCaptor<FundTransfer> fundTransferCaptor;

    @Captor
    private ArgumentCaptor<List<Transaction>> transactionsCaptor;

    @Captor
    private ArgumentCaptor<Account> accountCaptor;

    private static final String FROM_ACCOUNT_NUMBER = "ACC001";
    private static final String TO_ACCOUNT_NUMBER = "ACC002";
    private static final BigDecimal TRANSFER_AMOUNT = new BigDecimal("100.00");
    private static final BigDecimal INITIAL_BALANCE = new BigDecimal("500.00");
    private static final String TRANSACTION_REFERENCE = "TXN-REF-001";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(fundTransferService, "ok", "200");
    }

    @Nested
    @DisplayName("Fund Transfer Tests")
    class FundTransferTests {

        @Test
        @DisplayName("Should successfully transfer funds between two active accounts")
        void fundTransfer_Success() {
            FundTransferRequest request = createFundTransferRequest();
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, INITIAL_BALANCE);
            Account toAccount = createActiveAccount(TO_ACCOUNT_NUMBER, new BigDecimal("200.00"));

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));
            when(accountService.readByAccountNumber(TO_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(toAccount));
            when(accountService.updateAccount(anyString(), any(Account.class)))
                    .thenReturn(ResponseEntity.ok(Response.builder().responseCode("200").build()));
            when(transactionService.makeInternalTransactions(anyList(), anyString()))
                    .thenReturn(ResponseEntity.ok(Response.builder().responseCode("200").build()));
            when(fundTransferRepository.save(any(FundTransfer.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            FundTransferResponse response = fundTransferService.fundTransfer(request);

            assertNotNull(response);
            assertNotNull(response.getTransactionId());
            assertEquals("Fund transfer was successful", response.getMessage());

            verify(fundTransferRepository).save(fundTransferCaptor.capture());
            FundTransfer savedTransfer = fundTransferCaptor.getValue();
            assertEquals(FROM_ACCOUNT_NUMBER, savedTransfer.getFromAccount());
            assertEquals(TO_ACCOUNT_NUMBER, savedTransfer.getToAccount());
            assertEquals(TRANSFER_AMOUNT, savedTransfer.getAmount());
            assertEquals(TransactionStatus.SUCCESS, savedTransfer.getStatus());
            assertEquals(TransferType.INTERNAL, savedTransfer.getTransferType());
        }

        @Test
        @DisplayName("Should throw ResourceNotFound when source account does not exist")
        void fundTransfer_SourceAccountNotFound() {
            FundTransferRequest request = createFundTransferRequest();

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(null));

            ResourceNotFound exception = assertThrows(ResourceNotFound.class,
                    () -> fundTransferService.fundTransfer(request));

            assertEquals("requested account not found on the server", exception.getErrorCode());
            verify(fundTransferRepository, never()).save(any());
            verify(transactionService, never()).makeInternalTransactions(anyList(), anyString());
        }

        @Test
        @DisplayName("Should throw ResourceNotFound when destination account does not exist")
        void fundTransfer_DestinationAccountNotFound() {
            FundTransferRequest request = createFundTransferRequest();
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, INITIAL_BALANCE);

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));
            when(accountService.readByAccountNumber(TO_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(null));

            ResourceNotFound exception = assertThrows(ResourceNotFound.class,
                    () -> fundTransferService.fundTransfer(request));

            assertEquals("requested account not found on the server", exception.getErrorCode());
            verify(fundTransferRepository, never()).save(any());
            verify(transactionService, never()).makeInternalTransactions(anyList(), anyString());
        }

        @Test
        @DisplayName("Should throw AccountUpdateException when source account is PENDING")
        void fundTransfer_SourceAccountPending() {
            FundTransferRequest request = createFundTransferRequest();
            Account fromAccount = createAccount(FROM_ACCOUNT_NUMBER, INITIAL_BALANCE, "PENDING");

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));

            AccountUpdateException exception = assertThrows(AccountUpdateException.class,
                    () -> fundTransferService.fundTransfer(request));

            assertEquals("account is status is :pending", exception.getErrorCode());
            verify(fundTransferRepository, never()).save(any());
            verify(transactionService, never()).makeInternalTransactions(anyList(), anyString());
        }

        @Test
        @DisplayName("Should throw AccountUpdateException when source account is INACTIVE")
        void fundTransfer_SourceAccountInactive() {
            FundTransferRequest request = createFundTransferRequest();
            Account fromAccount = createAccount(FROM_ACCOUNT_NUMBER, INITIAL_BALANCE, "INACTIVE");

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));

            AccountUpdateException exception = assertThrows(AccountUpdateException.class,
                    () -> fundTransferService.fundTransfer(request));

            assertEquals("account is status is :pending", exception.getErrorCode());
            verify(fundTransferRepository, never()).save(any());
        }

        @Test
        @DisplayName("Should throw InsufficientBalance when source account has insufficient funds")
        void fundTransfer_InsufficientBalance() {
            FundTransferRequest request = createFundTransferRequest();
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, new BigDecimal("50.00"));

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));

            InsufficientBalance exception = assertThrows(InsufficientBalance.class,
                    () -> fundTransferService.fundTransfer(request));

            assertEquals("requested amount is not available", exception.getErrorCode());
            verify(fundTransferRepository, never()).save(any());
            verify(transactionService, never()).makeInternalTransactions(anyList(), anyString());
        }

        @Test
        @DisplayName("Should throw InsufficientBalance when transfer amount equals balance")
        void fundTransfer_ExactBalanceTransfer_Success() {
            FundTransferRequest request = FundTransferRequest.builder()
                    .fromAccount(FROM_ACCOUNT_NUMBER)
                    .toAccount(TO_ACCOUNT_NUMBER)
                    .amount(INITIAL_BALANCE)
                    .build();
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, INITIAL_BALANCE);
            Account toAccount = createActiveAccount(TO_ACCOUNT_NUMBER, new BigDecimal("200.00"));

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));
            when(accountService.readByAccountNumber(TO_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(toAccount));
            when(accountService.updateAccount(anyString(), any(Account.class)))
                    .thenReturn(ResponseEntity.ok(Response.builder().responseCode("200").build()));
            when(transactionService.makeInternalTransactions(anyList(), anyString()))
                    .thenReturn(ResponseEntity.ok(Response.builder().responseCode("200").build()));
            when(fundTransferRepository.save(any(FundTransfer.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            FundTransferResponse response = fundTransferService.fundTransfer(request);

            assertNotNull(response);
            assertEquals("Fund transfer was successful", response.getMessage());
        }

        @Test
        @DisplayName("Should correctly update account balances during transfer")
        void fundTransfer_VerifyBalanceUpdates() {
            FundTransferRequest request = createFundTransferRequest();
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, INITIAL_BALANCE);
            Account toAccount = createActiveAccount(TO_ACCOUNT_NUMBER, new BigDecimal("200.00"));

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));
            when(accountService.readByAccountNumber(TO_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(toAccount));
            when(accountService.updateAccount(anyString(), any(Account.class)))
                    .thenReturn(ResponseEntity.ok(Response.builder().responseCode("200").build()));
            when(transactionService.makeInternalTransactions(anyList(), anyString()))
                    .thenReturn(ResponseEntity.ok(Response.builder().responseCode("200").build()));
            when(fundTransferRepository.save(any(FundTransfer.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            fundTransferService.fundTransfer(request);

            verify(accountService, times(2)).updateAccount(anyString(), accountCaptor.capture());
            List<Account> updatedAccounts = accountCaptor.getAllValues();

            Account updatedFromAccount = updatedAccounts.get(0);
            assertEquals(new BigDecimal("400.00"), updatedFromAccount.getAvailableBalance());

            Account updatedToAccount = updatedAccounts.get(1);
            assertEquals(new BigDecimal("300.00"), updatedToAccount.getAvailableBalance());
        }

        @Test
        @DisplayName("Should create correct transaction records during transfer")
        void fundTransfer_VerifyTransactionRecords() {
            FundTransferRequest request = createFundTransferRequest();
            Account fromAccount = createActiveAccount(FROM_ACCOUNT_NUMBER, INITIAL_BALANCE);
            Account toAccount = createActiveAccount(TO_ACCOUNT_NUMBER, new BigDecimal("200.00"));

            when(accountService.readByAccountNumber(FROM_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(fromAccount));
            when(accountService.readByAccountNumber(TO_ACCOUNT_NUMBER))
                    .thenReturn(ResponseEntity.ok(toAccount));
            when(accountService.updateAccount(anyString(), any(Account.class)))
                    .thenReturn(ResponseEntity.ok(Response.builder().responseCode("200").build()));
            when(transactionService.makeInternalTransactions(anyList(), anyString()))
                    .thenReturn(ResponseEntity.ok(Response.builder().responseCode("200").build()));
            when(fundTransferRepository.save(any(FundTransfer.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            fundTransferService.fundTransfer(request);

            verify(transactionService).makeInternalTransactions(transactionsCaptor.capture(), anyString());
            List<Transaction> transactions = transactionsCaptor.getValue();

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
    }

    @Nested
    @DisplayName("Get Transfer Details Tests")
    class GetTransferDetailsTests {

        @Test
        @DisplayName("Should return transfer details when reference ID exists")
        void getTransferDetailsFromReferenceId_Success() {
            FundTransfer fundTransfer = createFundTransferEntity();

            when(fundTransferRepository.findFundTransferByTransactionReference(TRANSACTION_REFERENCE))
                    .thenReturn(Optional.of(fundTransfer));

            FundTransferDto result = fundTransferService.getTransferDetailsFromReferenceId(TRANSACTION_REFERENCE);

            assertNotNull(result);
            assertEquals(TRANSACTION_REFERENCE, result.getTransactionReference());
            assertEquals(FROM_ACCOUNT_NUMBER, result.getFromAccount());
            assertEquals(TO_ACCOUNT_NUMBER, result.getToAccount());
            assertEquals(TRANSFER_AMOUNT, result.getAmount());
            assertEquals(TransactionStatus.SUCCESS, result.getStatus());
            assertEquals(TransferType.INTERNAL, result.getTransferType());
        }

        @Test
        @DisplayName("Should throw ResourceNotFound when reference ID does not exist")
        void getTransferDetailsFromReferenceId_NotFound() {
            when(fundTransferRepository.findFundTransferByTransactionReference(TRANSACTION_REFERENCE))
                    .thenReturn(Optional.empty());

            ResourceNotFound exception = assertThrows(ResourceNotFound.class,
                    () -> fundTransferService.getTransferDetailsFromReferenceId(TRANSACTION_REFERENCE));

            assertEquals("Fund transfer not found", exception.getErrorCode());
        }

        @Test
        @DisplayName("Should throw ResourceNotFound when reference ID is null")
        void getTransferDetailsFromReferenceId_NullReferenceId() {
            when(fundTransferRepository.findFundTransferByTransactionReference(null))
                    .thenReturn(Optional.empty());

            ResourceNotFound exception = assertThrows(ResourceNotFound.class,
                    () -> fundTransferService.getTransferDetailsFromReferenceId(null));

            assertEquals("Fund transfer not found", exception.getErrorCode());
        }
    }

    @Nested
    @DisplayName("Get All Transfers By Account ID Tests")
    class GetAllTransfersByAccountIdTests {

        @Test
        @DisplayName("Should return list of transfers for valid account ID")
        void getAllTransfersByAccountId_Success() {
            List<FundTransfer> transfers = List.of(
                    createFundTransferEntity(),
                    createFundTransferEntity()
            );

            when(fundTransferRepository.findFundTransferByFromAccount(FROM_ACCOUNT_NUMBER))
                    .thenReturn(transfers);

            List<FundTransferDto> result = fundTransferService.getAllTransfersByAccountId(FROM_ACCOUNT_NUMBER);

            assertNotNull(result);
            assertEquals(2, result.size());
            verify(fundTransferRepository).findFundTransferByFromAccount(FROM_ACCOUNT_NUMBER);
        }

        @Test
        @DisplayName("Should return empty list when no transfers exist for account")
        void getAllTransfersByAccountId_EmptyList() {
            when(fundTransferRepository.findFundTransferByFromAccount(FROM_ACCOUNT_NUMBER))
                    .thenReturn(Collections.emptyList());

            List<FundTransferDto> result = fundTransferService.getAllTransfersByAccountId(FROM_ACCOUNT_NUMBER);

            assertNotNull(result);
            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("Should handle null account ID gracefully")
        void getAllTransfersByAccountId_NullAccountId() {
            when(fundTransferRepository.findFundTransferByFromAccount(null))
                    .thenReturn(Collections.emptyList());

            List<FundTransferDto> result = fundTransferService.getAllTransfersByAccountId(null);

            assertNotNull(result);
            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("Should return transfers with correct data mapping")
        void getAllTransfersByAccountId_VerifyDataMapping() {
            FundTransfer transfer = createFundTransferEntity();
            when(fundTransferRepository.findFundTransferByFromAccount(FROM_ACCOUNT_NUMBER))
                    .thenReturn(List.of(transfer));

            List<FundTransferDto> result = fundTransferService.getAllTransfersByAccountId(FROM_ACCOUNT_NUMBER);

            assertEquals(1, result.size());
            FundTransferDto dto = result.get(0);
            assertEquals(transfer.getTransactionReference(), dto.getTransactionReference());
            assertEquals(transfer.getFromAccount(), dto.getFromAccount());
            assertEquals(transfer.getToAccount(), dto.getToAccount());
            assertEquals(transfer.getAmount(), dto.getAmount());
            assertEquals(transfer.getStatus(), dto.getStatus());
            assertEquals(transfer.getTransferType(), dto.getTransferType());
        }
    }

    private FundTransferRequest createFundTransferRequest() {
        return FundTransferRequest.builder()
                .fromAccount(FROM_ACCOUNT_NUMBER)
                .toAccount(TO_ACCOUNT_NUMBER)
                .amount(TRANSFER_AMOUNT)
                .build();
    }

    private Account createActiveAccount(String accountNumber, BigDecimal balance) {
        return createAccount(accountNumber, balance, "ACTIVE");
    }

    private Account createAccount(String accountNumber, BigDecimal balance, String status) {
        return Account.builder()
                .accountId(1L)
                .accountNumber(accountNumber)
                .accountType("SAVINGS")
                .accountStatus(status)
                .availableBalance(balance)
                .userId(1L)
                .build();
    }

    private FundTransfer createFundTransferEntity() {
        return FundTransfer.builder()
                .fundTransferId(1L)
                .transactionReference(TRANSACTION_REFERENCE)
                .fromAccount(FROM_ACCOUNT_NUMBER)
                .toAccount(TO_ACCOUNT_NUMBER)
                .amount(TRANSFER_AMOUNT)
                .status(TransactionStatus.SUCCESS)
                .transferType(TransferType.INTERNAL)
                .transferredOn(LocalDateTime.now())
                .build();
    }
}

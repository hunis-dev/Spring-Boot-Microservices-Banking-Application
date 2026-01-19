package org.training.transactions.service.implementation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
import org.training.transactions.repository.TransactionRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransactionServiceImplTest {

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private AccountService accountService;

    @InjectMocks
    private TransactionServiceImpl transactionService;

    private Account activeAccount;
    private Account inactiveAccount;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(transactionService, "ok", "200");

        activeAccount = Account.builder()
                .accountId(1L)
                .accountNumber("ACC0000001")
                .accountType("SAVINGS")
                .accountStatus("ACTIVE")
                .availableBalance(BigDecimal.valueOf(5000))
                .userId(1L)
                .build();

        inactiveAccount = Account.builder()
                .accountId(2L)
                .accountNumber("ACC0000002")
                .accountType("SAVINGS")
                .accountStatus("INACTIVE")
                .availableBalance(BigDecimal.valueOf(1000))
                .userId(2L)
                .build();
    }

    @Test
    @DisplayName("Should successfully process deposit transaction and update account balance")
    void addTransaction_Deposit_Success() {
        TransactionDto depositDto = TransactionDto.builder()
                .accountId("ACC0000001")
                .transactionType("DEPOSIT")
                .amount(BigDecimal.valueOf(500))
                .description("Cash deposit")
                .build();

        when(accountService.readByAccountNumber("ACC0000001"))
                .thenReturn(ResponseEntity.ok(activeAccount));
        when(transactionRepository.save(any(Transaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Response response = transactionService.addTransaction(depositDto);

        assertNotNull(response);
        assertEquals("200", response.getResponseCode());
        assertEquals("Transaction completed successfully", response.getMessage());

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountService).updateAccount(eq("ACC0000001"), accountCaptor.capture());
        assertEquals(BigDecimal.valueOf(5500), accountCaptor.getValue().getAvailableBalance());

        verify(transactionRepository).save(any(Transaction.class));
    }

    @Test
    @DisplayName("Should successfully process withdrawal transaction when sufficient balance exists")
    void addTransaction_Withdrawal_Success() {
        TransactionDto withdrawalDto = TransactionDto.builder()
                .accountId("ACC0000001")
                .transactionType("WITHDRAWAL")
                .amount(BigDecimal.valueOf(1000))
                .description("ATM withdrawal")
                .build();

        when(accountService.readByAccountNumber("ACC0000001"))
                .thenReturn(ResponseEntity.ok(activeAccount));
        when(transactionRepository.save(any(Transaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Response response = transactionService.addTransaction(withdrawalDto);

        assertNotNull(response);
        assertEquals("200", response.getResponseCode());

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountService).updateAccount(eq("ACC0000001"), accountCaptor.capture());
        assertEquals(BigDecimal.valueOf(4000), accountCaptor.getValue().getAvailableBalance());

        ArgumentCaptor<Transaction> transactionCaptor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository).save(transactionCaptor.capture());
        assertEquals(BigDecimal.valueOf(-1000), transactionCaptor.getValue().getAmount());
    }

    @Test
    @DisplayName("Should throw ResourceNotFound when account does not exist")
    void addTransaction_AccountNotFound_ThrowsException() {
        TransactionDto transactionDto = TransactionDto.builder()
                .accountId("INVALID_ACC")
                .transactionType("DEPOSIT")
                .amount(BigDecimal.valueOf(100))
                .build();

        when(accountService.readByAccountNumber("INVALID_ACC"))
                .thenReturn(ResponseEntity.ok(null));

        assertThrows(ResourceNotFound.class, () -> transactionService.addTransaction(transactionDto));

        verify(transactionRepository, never()).save(any());
        verify(accountService, never()).updateAccount(any(), any());
    }

    @Test
    @DisplayName("Should throw InsufficientBalance when withdrawal amount exceeds available balance")
    void addTransaction_Withdrawal_InsufficientBalance_ThrowsException() {
        TransactionDto withdrawalDto = TransactionDto.builder()
                .accountId("ACC0000001")
                .transactionType("WITHDRAWAL")
                .amount(BigDecimal.valueOf(10000))
                .description("Large withdrawal")
                .build();

        when(accountService.readByAccountNumber("ACC0000001"))
                .thenReturn(ResponseEntity.ok(activeAccount));

        assertThrows(InsufficientBalance.class, () -> transactionService.addTransaction(withdrawalDto));

        verify(transactionRepository, never()).save(any());
        verify(accountService, never()).updateAccount(any(), any());
    }

    @Test
    @DisplayName("Should throw AccountStatusException when withdrawing from inactive account")
    void addTransaction_Withdrawal_InactiveAccount_ThrowsException() {
        TransactionDto withdrawalDto = TransactionDto.builder()
                .accountId("ACC0000002")
                .transactionType("WITHDRAWAL")
                .amount(BigDecimal.valueOf(100))
                .description("Withdrawal attempt")
                .build();

        when(accountService.readByAccountNumber("ACC0000002"))
                .thenReturn(ResponseEntity.ok(inactiveAccount));

        assertThrows(AccountStatusException.class, () -> transactionService.addTransaction(withdrawalDto));

        verify(transactionRepository, never()).save(any());
        verify(accountService, never()).updateAccount(any(), any());
    }
}

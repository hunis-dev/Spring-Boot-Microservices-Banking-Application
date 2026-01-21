package org.training.account.service.service.implementation;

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
import org.training.account.service.exception.*;
import org.training.account.service.external.SequenceService;
import org.training.account.service.external.TransactionService;
import org.training.account.service.external.UserService;
import org.training.account.service.model.AccountStatus;
import org.training.account.service.model.AccountType;
import org.training.account.service.model.dto.AccountDto;
import org.training.account.service.model.dto.AccountStatusUpdate;
import org.training.account.service.model.dto.external.SequenceDto;
import org.training.account.service.model.dto.external.TransactionResponse;
import org.training.account.service.model.dto.external.UserDto;
import org.training.account.service.model.dto.response.Response;
import org.training.account.service.model.entity.Account;
import org.training.account.service.repository.AccountRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountServiceImplTest {

    @Mock
    private UserService userService;

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private SequenceService sequenceService;

    @Mock
    private TransactionService transactionService;

    @InjectMocks
    private AccountServiceImpl accountService;

    private static final String ACCOUNT_NUMBER = "0600140000001";
    private static final Long USER_ID = 1L;
    private static final String SUCCESS_CODE = "OK";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(accountService, "success", SUCCESS_CODE);
    }

    private Account createAccount(AccountStatus status, BigDecimal balance) {
        return Account.builder()
                .accountId(1L)
                .accountNumber(ACCOUNT_NUMBER)
                .accountType(AccountType.SAVINGS_ACCOUNT)
                .accountStatus(status)
                .availableBalance(balance)
                .userId(USER_ID)
                .openingDate(LocalDate.now())
                .build();
    }

    private AccountDto createAccountDto() {
        return AccountDto.builder()
                .accountId(1L)
                .accountNumber(ACCOUNT_NUMBER)
                .accountType("SAVINGS_ACCOUNT")
                .accountStatus("ACTIVE")
                .availableBalance(BigDecimal.valueOf(1000))
                .userId(USER_ID)
                .build();
    }

    private UserDto createUserDto() {
        return UserDto.builder()
                .userId(USER_ID)
                .firstName("John")
                .lastName("Doe")
                .emailId("john.doe@example.com")
                .build();
    }

    private SequenceDto createSequenceDto(long accountNumber) {
        SequenceDto sequenceDto = new SequenceDto();
        sequenceDto.setSequenceId(1L);
        sequenceDto.setAccountNumber(accountNumber);
        return sequenceDto;
    }

    @Nested
    @DisplayName("Create Account Tests")
    class CreateAccountTests {

        @Test
        @DisplayName("Should successfully create a new account")
        void createAccount_Success() {
            AccountDto accountDto = createAccountDto();
            accountDto.setAccountNumber(null);
            UserDto userDto = createUserDto();
            SequenceDto sequenceDto = createSequenceDto(1L);

            when(userService.readUserById(USER_ID)).thenReturn(ResponseEntity.ok(userDto));
            when(accountRepository.findAccountByUserIdAndAccountType(USER_ID, AccountType.SAVINGS_ACCOUNT))
                    .thenReturn(Optional.empty());
            when(sequenceService.generateAccountNumber()).thenReturn(sequenceDto);
            when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

            Response response = accountService.createAccount(accountDto);

            assertNotNull(response);
            assertEquals(SUCCESS_CODE, response.getResponseCode());
            assertTrue(response.getMessage().contains("Account created successfully"));

            ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
            verify(accountRepository).save(accountCaptor.capture());

            Account savedAccount = accountCaptor.getValue();
            assertEquals("0600140000001", savedAccount.getAccountNumber());
            assertEquals(AccountStatus.PENDING, savedAccount.getAccountStatus());
            assertEquals(BigDecimal.ZERO, savedAccount.getAvailableBalance());
            assertEquals(AccountType.SAVINGS_ACCOUNT, savedAccount.getAccountType());
        }

        @Test
        @DisplayName("Should throw ResourceNotFound when user does not exist")
        void createAccount_UserNotFound() {
            AccountDto accountDto = createAccountDto();

            when(userService.readUserById(USER_ID)).thenReturn(ResponseEntity.ok(null));

            ResourceNotFound exception = assertThrows(ResourceNotFound.class,
                    () -> accountService.createAccount(accountDto));

            assertEquals("user not found on the server", exception.getErrorCode());
            verify(accountRepository, never()).save(any(Account.class));
        }

        @Test
        @DisplayName("Should throw ResourceConflict when account already exists for user and type")
        void createAccount_AccountAlreadyExists() {
            AccountDto accountDto = createAccountDto();
            UserDto userDto = createUserDto();
            Account existingAccount = createAccount(AccountStatus.ACTIVE, BigDecimal.valueOf(1000));

            when(userService.readUserById(USER_ID)).thenReturn(ResponseEntity.ok(userDto));
            when(accountRepository.findAccountByUserIdAndAccountType(USER_ID, AccountType.SAVINGS_ACCOUNT))
                    .thenReturn(Optional.of(existingAccount));

            ResourceConflict exception = assertThrows(ResourceConflict.class,
                    () -> accountService.createAccount(accountDto));

            assertEquals("Account already exists on the server", exception.getErrorCode());
            verify(accountRepository, never()).save(any(Account.class));
        }

        @Test
        @DisplayName("Should create account with FIXED_DEPOSIT type")
        void createAccount_FixedDepositType() {
            AccountDto accountDto = createAccountDto();
            accountDto.setAccountType("FIXED_DEPOSIT");
            UserDto userDto = createUserDto();
            SequenceDto sequenceDto = createSequenceDto(2L);

            when(userService.readUserById(USER_ID)).thenReturn(ResponseEntity.ok(userDto));
            when(accountRepository.findAccountByUserIdAndAccountType(USER_ID, AccountType.FIXED_DEPOSIT))
                    .thenReturn(Optional.empty());
            when(sequenceService.generateAccountNumber()).thenReturn(sequenceDto);
            when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

            Response response = accountService.createAccount(accountDto);

            assertNotNull(response);
            assertEquals(SUCCESS_CODE, response.getResponseCode());

            ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
            verify(accountRepository).save(accountCaptor.capture());
            assertEquals(AccountType.FIXED_DEPOSIT, accountCaptor.getValue().getAccountType());
        }

        @Test
        @DisplayName("Should create account with LOAN_ACCOUNT type")
        void createAccount_LoanAccountType() {
            AccountDto accountDto = createAccountDto();
            accountDto.setAccountType("LOAN_ACCOUNT");
            UserDto userDto = createUserDto();
            SequenceDto sequenceDto = createSequenceDto(3L);

            when(userService.readUserById(USER_ID)).thenReturn(ResponseEntity.ok(userDto));
            when(accountRepository.findAccountByUserIdAndAccountType(USER_ID, AccountType.LOAN_ACCOUNT))
                    .thenReturn(Optional.empty());
            when(sequenceService.generateAccountNumber()).thenReturn(sequenceDto);
            when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

            Response response = accountService.createAccount(accountDto);

            assertNotNull(response);
            assertEquals(SUCCESS_CODE, response.getResponseCode());

            ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
            verify(accountRepository).save(accountCaptor.capture());
            assertEquals(AccountType.LOAN_ACCOUNT, accountCaptor.getValue().getAccountType());
        }
    }

    @Nested
    @DisplayName("Update Status Tests")
    class UpdateStatusTests {

        @Test
        @DisplayName("Should successfully update account status from PENDING to ACTIVE")
        void updateStatus_Success() {
            Account account = createAccount(AccountStatus.PENDING, BigDecimal.valueOf(1500));
            AccountStatusUpdate statusUpdate = new AccountStatusUpdate();
            statusUpdate.setAccountStatus(AccountStatus.ACTIVE);

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.of(account));
            when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

            Response response = accountService.updateStatus(ACCOUNT_NUMBER, statusUpdate);

            assertNotNull(response);
            assertEquals(SUCCESS_CODE, response.getResponseCode());
            assertEquals("Account updated successfully", response.getMessage());

            ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
            verify(accountRepository).save(accountCaptor.capture());
            assertEquals(AccountStatus.ACTIVE, accountCaptor.getValue().getAccountStatus());
        }

        @Test
        @DisplayName("Should throw AccountStatusException when account is already ACTIVE")
        void updateStatus_AccountAlreadyActive() {
            Account account = createAccount(AccountStatus.ACTIVE, BigDecimal.valueOf(1500));
            AccountStatusUpdate statusUpdate = new AccountStatusUpdate();
            statusUpdate.setAccountStatus(AccountStatus.ACTIVE);

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.of(account));

            AccountStatusException exception = assertThrows(AccountStatusException.class,
                    () -> accountService.updateStatus(ACCOUNT_NUMBER, statusUpdate));

            assertEquals("Account is inactive/closed", exception.getErrorCode());
            verify(accountRepository, never()).save(any(Account.class));
        }

        @Test
        @DisplayName("Should throw InSufficientFunds when balance is below minimum (Rs.1000)")
        void updateStatus_InsufficientMinimumBalance() {
            Account account = createAccount(AccountStatus.PENDING, BigDecimal.valueOf(500));
            AccountStatusUpdate statusUpdate = new AccountStatusUpdate();
            statusUpdate.setAccountStatus(AccountStatus.ACTIVE);

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.of(account));

            InSufficientFunds exception = assertThrows(InSufficientFunds.class,
                    () -> accountService.updateStatus(ACCOUNT_NUMBER, statusUpdate));

            assertEquals("Minimum balance of Rs.1000 is required", exception.getErrorCode());
            verify(accountRepository, never()).save(any(Account.class));
        }

        @Test
        @DisplayName("Should throw InSufficientFunds when balance is zero")
        void updateStatus_ZeroBalance() {
            Account account = createAccount(AccountStatus.PENDING, BigDecimal.ZERO);
            AccountStatusUpdate statusUpdate = new AccountStatusUpdate();
            statusUpdate.setAccountStatus(AccountStatus.ACTIVE);

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.of(account));

            InSufficientFunds exception = assertThrows(InSufficientFunds.class,
                    () -> accountService.updateStatus(ACCOUNT_NUMBER, statusUpdate));

            assertEquals("Minimum balance of Rs.1000 is required", exception.getErrorCode());
            verify(accountRepository, never()).save(any(Account.class));
        }

        @Test
        @DisplayName("Should throw InSufficientFunds when balance is negative")
        void updateStatus_NegativeBalance() {
            Account account = createAccount(AccountStatus.PENDING, BigDecimal.valueOf(-100));
            AccountStatusUpdate statusUpdate = new AccountStatusUpdate();
            statusUpdate.setAccountStatus(AccountStatus.ACTIVE);

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.of(account));

            InSufficientFunds exception = assertThrows(InSufficientFunds.class,
                    () -> accountService.updateStatus(ACCOUNT_NUMBER, statusUpdate));

            assertEquals("Minimum balance of Rs.1000 is required", exception.getErrorCode());
            verify(accountRepository, never()).save(any(Account.class));
        }

        @Test
        @DisplayName("Should throw ResourceNotFound when account does not exist")
        void updateStatus_AccountNotFound() {
            AccountStatusUpdate statusUpdate = new AccountStatusUpdate();
            statusUpdate.setAccountStatus(AccountStatus.ACTIVE);

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.empty());

            ResourceNotFound exception = assertThrows(ResourceNotFound.class,
                    () -> accountService.updateStatus(ACCOUNT_NUMBER, statusUpdate));

            assertEquals("Account not on the server", exception.getErrorCode());
            verify(accountRepository, never()).save(any(Account.class));
        }

        @Test
        @DisplayName("Should successfully update status when balance is exactly Rs.1000")
        void updateStatus_ExactMinimumBalance() {
            Account account = createAccount(AccountStatus.PENDING, BigDecimal.valueOf(1000));
            AccountStatusUpdate statusUpdate = new AccountStatusUpdate();
            statusUpdate.setAccountStatus(AccountStatus.ACTIVE);

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.of(account));
            when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

            Response response = accountService.updateStatus(ACCOUNT_NUMBER, statusUpdate);

            assertNotNull(response);
            assertEquals(SUCCESS_CODE, response.getResponseCode());
        }

        @Test
        @DisplayName("Should successfully update status when balance is above Rs.1000")
        void updateStatus_AboveMinimumBalance() {
            Account account = createAccount(AccountStatus.PENDING, BigDecimal.valueOf(1001));
            AccountStatusUpdate statusUpdate = new AccountStatusUpdate();
            statusUpdate.setAccountStatus(AccountStatus.ACTIVE);

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.of(account));
            when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

            Response response = accountService.updateStatus(ACCOUNT_NUMBER, statusUpdate);

            assertNotNull(response);
            assertEquals(SUCCESS_CODE, response.getResponseCode());
        }
    }

    @Nested
    @DisplayName("Close Account Tests")
    class CloseAccountTests {

        @Test
        @DisplayName("Should successfully close account with zero balance")
        void closeAccount_Success() {
            Account account = createAccount(AccountStatus.ACTIVE, BigDecimal.ZERO);

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.of(account));

            Response response = accountService.closeAccount(ACCOUNT_NUMBER);

            assertNotNull(response);
            assertEquals(SUCCESS_CODE, response.getMessage());
        }

        @Test
        @DisplayName("Should throw AccountClosingException when balance is not zero")
        void closeAccount_NonZeroBalance() {
            Account account = createAccount(AccountStatus.ACTIVE, BigDecimal.valueOf(100));

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.of(account));

            AccountClosingException exception = assertThrows(AccountClosingException.class,
                    () -> accountService.closeAccount(ACCOUNT_NUMBER));

            assertEquals("Balance should be zero", exception.getErrorMessage());
        }

        @Test
        @DisplayName("Should throw AccountClosingException when balance is negative")
        void closeAccount_NegativeBalance() {
            Account account = createAccount(AccountStatus.ACTIVE, BigDecimal.valueOf(-50));

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.of(account));

            AccountClosingException exception = assertThrows(AccountClosingException.class,
                    () -> accountService.closeAccount(ACCOUNT_NUMBER));

            assertEquals("Balance should be zero", exception.getErrorMessage());
        }

        @Test
        @DisplayName("Should throw ResourceNotFound when account does not exist")
        void closeAccount_AccountNotFound() {
            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.empty());

            assertThrows(ResourceNotFound.class,
                    () -> accountService.closeAccount(ACCOUNT_NUMBER));
        }

        @Test
        @DisplayName("Should throw AccountClosingException when balance has decimal value")
        void closeAccount_DecimalBalance() {
            Account account = createAccount(AccountStatus.ACTIVE, BigDecimal.valueOf(0.01));

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.of(account));

            AccountClosingException exception = assertThrows(AccountClosingException.class,
                    () -> accountService.closeAccount(ACCOUNT_NUMBER));

            assertEquals("Balance should be zero", exception.getErrorMessage());
        }
    }

    @Nested
    @DisplayName("Read Account By Account Number Tests")
    class ReadAccountByAccountNumberTests {

        @Test
        @DisplayName("Should return account details for valid account number")
        void readAccountByAccountNumber_Success() {
            Account account = createAccount(AccountStatus.ACTIVE, BigDecimal.valueOf(1000));

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.of(account));

            AccountDto result = accountService.readAccountByAccountNumber(ACCOUNT_NUMBER);

            assertNotNull(result);
            assertEquals(ACCOUNT_NUMBER, result.getAccountNumber());
            assertEquals("ACTIVE", result.getAccountStatus());
            assertEquals("SAVINGS_ACCOUNT", result.getAccountType());
        }

        @Test
        @DisplayName("Should throw ResourceNotFound when account does not exist")
        void readAccountByAccountNumber_NotFound() {
            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.empty());

            assertThrows(ResourceNotFound.class,
                    () -> accountService.readAccountByAccountNumber(ACCOUNT_NUMBER));
        }
    }

    @Nested
    @DisplayName("Update Account Tests")
    class UpdateAccountTests {

        @Test
        @DisplayName("Should successfully update account details")
        void updateAccount_Success() {
            Account account = createAccount(AccountStatus.ACTIVE, BigDecimal.valueOf(1000));
            AccountDto accountDto = createAccountDto();
            accountDto.setAvailableBalance(BigDecimal.valueOf(2000));

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.of(account));
            when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

            Response response = accountService.updateAccount(ACCOUNT_NUMBER, accountDto);

            assertNotNull(response);
            assertEquals(SUCCESS_CODE, response.getResponseCode());
            assertEquals("Account updated successfully", response.getMessage());
        }

        @Test
        @DisplayName("Should throw ResourceNotFound when account does not exist")
        void updateAccount_NotFound() {
            AccountDto accountDto = createAccountDto();

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.empty());

            ResourceNotFound exception = assertThrows(ResourceNotFound.class,
                    () -> accountService.updateAccount(ACCOUNT_NUMBER, accountDto));

            assertEquals("Account not found on the server", exception.getErrorCode());
        }
    }

    @Nested
    @DisplayName("Get Balance Tests")
    class GetBalanceTests {

        @Test
        @DisplayName("Should return balance for valid account number")
        void getBalance_Success() {
            Account account = createAccount(AccountStatus.ACTIVE, BigDecimal.valueOf(1500.50));

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.of(account));

            String balance = accountService.getBalance(ACCOUNT_NUMBER);

            assertEquals("1500.5", balance);
        }

        @Test
        @DisplayName("Should throw ResourceNotFound when account does not exist")
        void getBalance_NotFound() {
            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.empty());

            assertThrows(ResourceNotFound.class,
                    () -> accountService.getBalance(ACCOUNT_NUMBER));
        }

        @Test
        @DisplayName("Should return zero balance")
        void getBalance_ZeroBalance() {
            Account account = createAccount(AccountStatus.ACTIVE, BigDecimal.ZERO);

            when(accountRepository.findAccountByAccountNumber(ACCOUNT_NUMBER))
                    .thenReturn(Optional.of(account));

            String balance = accountService.getBalance(ACCOUNT_NUMBER);

            assertEquals("0", balance);
        }
    }

    @Nested
    @DisplayName("Get Transactions From Account ID Tests")
    class GetTransactionsFromAccountIdTests {

        @Test
        @DisplayName("Should return transactions for valid account ID")
        void getTransactionsFromAccountId_Success() {
            List<TransactionResponse> expectedTransactions = List.of(
                    new TransactionResponse(),
                    new TransactionResponse()
            );

            when(transactionService.getTransactionsFromAccountId(ACCOUNT_NUMBER))
                    .thenReturn(expectedTransactions);

            List<TransactionResponse> result = accountService.getTransactionsFromAccountId(ACCOUNT_NUMBER);

            assertNotNull(result);
            assertEquals(2, result.size());
            verify(transactionService).getTransactionsFromAccountId(ACCOUNT_NUMBER);
        }

        @Test
        @DisplayName("Should return empty list when no transactions exist")
        void getTransactionsFromAccountId_EmptyList() {
            when(transactionService.getTransactionsFromAccountId(ACCOUNT_NUMBER))
                    .thenReturn(Collections.emptyList());

            List<TransactionResponse> result = accountService.getTransactionsFromAccountId(ACCOUNT_NUMBER);

            assertNotNull(result);
            assertTrue(result.isEmpty());
        }
    }

    @Nested
    @DisplayName("Read Account By User ID Tests")
    class ReadAccountByUserIdTests {

        @Test
        @DisplayName("Should return account details for valid user ID with ACTIVE account")
        void readAccountByUserId_Success() {
            Account account = createAccount(AccountStatus.ACTIVE, BigDecimal.valueOf(1000));

            when(accountRepository.findAccountByUserId(USER_ID))
                    .thenReturn(Optional.of(account));

            AccountDto result = accountService.readAccountByUserId(USER_ID);

            assertNotNull(result);
            assertEquals(ACCOUNT_NUMBER, result.getAccountNumber());
            assertEquals("ACTIVE", result.getAccountStatus());
            assertEquals("SAVINGS_ACCOUNT", result.getAccountType());
        }

        @Test
        @DisplayName("Should throw ResourceNotFound when no account exists for user")
        void readAccountByUserId_NotFound() {
            when(accountRepository.findAccountByUserId(USER_ID))
                    .thenReturn(Optional.empty());

            assertThrows(ResourceNotFound.class,
                    () -> accountService.readAccountByUserId(USER_ID));
        }

        @Test
        @DisplayName("Should throw AccountStatusException when account is not ACTIVE")
        void readAccountByUserId_AccountNotActive() {
            Account account = createAccount(AccountStatus.PENDING, BigDecimal.valueOf(1000));

            when(accountRepository.findAccountByUserId(USER_ID))
                    .thenReturn(Optional.of(account));

            AccountStatusException exception = assertThrows(AccountStatusException.class,
                    () -> accountService.readAccountByUserId(USER_ID));

            assertEquals("Account is inactive/closed", exception.getErrorCode());
        }

        @Test
        @DisplayName("Should throw AccountStatusException when account is BLOCKED")
        void readAccountByUserId_AccountBlocked() {
            Account account = createAccount(AccountStatus.BLOCKED, BigDecimal.valueOf(1000));

            when(accountRepository.findAccountByUserId(USER_ID))
                    .thenReturn(Optional.of(account));

            AccountStatusException exception = assertThrows(AccountStatusException.class,
                    () -> accountService.readAccountByUserId(USER_ID));

            assertEquals("Account is inactive/closed", exception.getErrorCode());
        }

        @Test
        @DisplayName("Should throw AccountStatusException when account is CLOSED")
        void readAccountByUserId_AccountClosed() {
            Account account = createAccount(AccountStatus.CLOSED, BigDecimal.valueOf(0));

            when(accountRepository.findAccountByUserId(USER_ID))
                    .thenReturn(Optional.of(account));

            AccountStatusException exception = assertThrows(AccountStatusException.class,
                    () -> accountService.readAccountByUserId(USER_ID));

            assertEquals("Account is inactive/closed", exception.getErrorCode());
        }
    }
}

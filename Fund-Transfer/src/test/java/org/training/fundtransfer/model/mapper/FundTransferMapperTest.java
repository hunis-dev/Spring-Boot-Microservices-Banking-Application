package org.training.fundtransfer.model.mapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.training.fundtransfer.model.TransactionStatus;
import org.training.fundtransfer.model.TransferType;
import org.training.fundtransfer.model.dto.FundTransferDto;
import org.training.fundtransfer.model.entity.FundTransfer;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FundTransferMapperTest {

    private FundTransferMapper fundTransferMapper;

    private static final String TRANSACTION_REFERENCE = "TXN-REF-001";
    private static final String FROM_ACCOUNT = "ACC001";
    private static final String TO_ACCOUNT = "ACC002";
    private static final BigDecimal AMOUNT = new BigDecimal("100.00");

    @BeforeEach
    void setUp() {
        fundTransferMapper = new FundTransferMapper();
    }

    @Nested
    @DisplayName("Convert To Entity Tests")
    class ConvertToEntityTests {

        @Test
        @DisplayName("Should convert DTO to entity with all fields")
        void convertToEntity_Success() {
            FundTransferDto dto = createFundTransferDto();

            FundTransfer entity = fundTransferMapper.convertToEntity(dto);

            assertNotNull(entity);
            assertEquals(dto.getTransactionReference(), entity.getTransactionReference());
            assertEquals(dto.getFromAccount(), entity.getFromAccount());
            assertEquals(dto.getToAccount(), entity.getToAccount());
            assertEquals(dto.getAmount(), entity.getAmount());
            assertEquals(dto.getStatus(), entity.getStatus());
            assertEquals(dto.getTransferType(), entity.getTransferType());
        }

        @Test
        @DisplayName("Should return empty entity when DTO is null")
        void convertToEntity_NullDto() {
            FundTransferDto nullDto = null;
            FundTransfer entity = fundTransferMapper.convertToEntity(nullDto);

            assertNotNull(entity);
            assertNull(entity.getTransactionReference());
            assertNull(entity.getFromAccount());
            assertNull(entity.getToAccount());
            assertNull(entity.getAmount());
        }

        @Test
        @DisplayName("Should handle DTO with null fields")
        void convertToEntity_DtoWithNullFields() {
            FundTransferDto dto = new FundTransferDto();

            FundTransfer entity = fundTransferMapper.convertToEntity(dto);

            assertNotNull(entity);
            assertNull(entity.getTransactionReference());
            assertNull(entity.getFromAccount());
        }
    }

    @Nested
    @DisplayName("Convert To DTO Tests")
    class ConvertToDtoTests {

        @Test
        @DisplayName("Should convert entity to DTO with all fields")
        void convertToDto_Success() {
            FundTransfer entity = createFundTransferEntity();

            FundTransferDto dto = fundTransferMapper.convertToDto(entity);

            assertNotNull(dto);
            assertEquals(entity.getTransactionReference(), dto.getTransactionReference());
            assertEquals(entity.getFromAccount(), dto.getFromAccount());
            assertEquals(entity.getToAccount(), dto.getToAccount());
            assertEquals(entity.getAmount(), dto.getAmount());
            assertEquals(entity.getStatus(), dto.getStatus());
            assertEquals(entity.getTransferType(), dto.getTransferType());
        }

        @Test
        @DisplayName("Should return empty DTO when entity is null")
        void convertToDto_NullEntity() {
            FundTransfer nullEntity = null;
            FundTransferDto dto = fundTransferMapper.convertToDto(nullEntity);

            assertNotNull(dto);
            assertNull(dto.getTransactionReference());
            assertNull(dto.getFromAccount());
            assertNull(dto.getToAccount());
            assertNull(dto.getAmount());
        }

        @Test
        @DisplayName("Should handle entity with null fields")
        void convertToDto_EntityWithNullFields() {
            FundTransfer entity = new FundTransfer();

            FundTransferDto dto = fundTransferMapper.convertToDto(entity);

            assertNotNull(dto);
            assertNull(dto.getTransactionReference());
            assertNull(dto.getFromAccount());
        }
    }

    @Nested
    @DisplayName("Convert To DTO List Tests")
    class ConvertToDtoListTests {

        @Test
        @DisplayName("Should convert list of entities to list of DTOs")
        void convertToDtoList_Success() {
            List<FundTransfer> entities = Arrays.asList(
                    createFundTransferEntity(),
                    createFundTransferEntity()
            );

            List<FundTransferDto> dtos = fundTransferMapper.convertToDtoList(entities);

            assertNotNull(dtos);
            assertEquals(2, dtos.size());
            assertEquals(TRANSACTION_REFERENCE, dtos.get(0).getTransactionReference());
        }

        @Test
        @DisplayName("Should return empty list when input list is empty")
        void convertToDtoList_EmptyList() {
            List<FundTransferDto> dtos = fundTransferMapper.convertToDtoList(Collections.emptyList());

            assertNotNull(dtos);
            assertTrue(dtos.isEmpty());
        }

        @Test
        @DisplayName("Should handle single element list")
        void convertToDtoList_SingleElement() {
            List<FundTransfer> entities = Collections.singletonList(createFundTransferEntity());

            List<FundTransferDto> dtos = fundTransferMapper.convertToDtoList(entities);

            assertNotNull(dtos);
            assertEquals(1, dtos.size());
        }
    }

    @Nested
    @DisplayName("Convert To Entity List Tests")
    class ConvertToEntityListTests {

        @Test
        @DisplayName("Should convert list of DTOs to list of entities")
        void covertToEntityList_Success() {
            List<FundTransferDto> dtos = Arrays.asList(
                    createFundTransferDto(),
                    createFundTransferDto()
            );

            List<FundTransfer> entities = fundTransferMapper.covertToEntityList(dtos);

            assertNotNull(entities);
            assertEquals(2, entities.size());
            assertEquals(TRANSACTION_REFERENCE, entities.get(0).getTransactionReference());
        }

        @Test
        @DisplayName("Should return empty list when input list is empty")
        void covertToEntityList_EmptyList() {
            List<FundTransferDto> emptyList = Collections.emptyList();
            List<FundTransfer> entities = fundTransferMapper.covertToEntityList(emptyList);

            assertNotNull(entities);
            assertTrue(entities.isEmpty());
        }
    }

    private FundTransferDto createFundTransferDto() {
        return FundTransferDto.builder()
                .transactionReference(TRANSACTION_REFERENCE)
                .fromAccount(FROM_ACCOUNT)
                .toAccount(TO_ACCOUNT)
                .amount(AMOUNT)
                .status(TransactionStatus.SUCCESS)
                .transferType(TransferType.INTERNAL)
                .transferredOn(LocalDateTime.now())
                .build();
    }

    private FundTransfer createFundTransferEntity() {
        return FundTransfer.builder()
                .fundTransferId(1L)
                .transactionReference(TRANSACTION_REFERENCE)
                .fromAccount(FROM_ACCOUNT)
                .toAccount(TO_ACCOUNT)
                .amount(AMOUNT)
                .status(TransactionStatus.SUCCESS)
                .transferType(TransferType.INTERNAL)
                .transferredOn(LocalDateTime.now())
                .build();
    }
}

package com.zzyl.nursing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.nursing.domain.Bed;
import com.zzyl.nursing.domain.NursingLevel;
import com.zzyl.nursing.domain.Room;
import com.zzyl.nursing.dto.CheckInApplyDto;
import com.zzyl.nursing.dto.CheckInConfigDto;
import com.zzyl.nursing.mapper.CheckInMapper;
import com.zzyl.nursing.mapper.FacilityMapper;
import com.zzyl.nursing.service.ContractNumberGenerator;
import com.zzyl.nursing.service.impl.CheckInServiceImpl;

class CheckInTest
{
    private final CheckInMapper mapper = mock(CheckInMapper.class);
    private final FacilityMapper facilities = mock(FacilityMapper.class);
    private final ContractNumberGenerator numbers = new ContractNumberGenerator();
    private final CheckInServiceImpl service = new CheckInServiceImpl(mapper, facilities, numbers, new ObjectMapper());
    private final LocalDateTime start = LocalDateTime.of(2026, 1, 2, 8, 3, 5);

    @Test
    void listOnlyLoadsPortraitsForDetailReaders()
    {
        LoginUser user = new LoginUser();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
        try
        {
            user.setPermissions(Set.of("nursing:checkIn:list"));
            service.pageQuery("周", null);
            verify(mapper).pageQuery("周", null, false);

            user.setPermissions(Set.of("nursing:checkIn:list", "nursing:checkIn:query"));
            service.pageQuery("周", null);
            verify(mapper).pageQuery("周", null, true);
        }
        finally
        {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void contractSequenceIsUniqueAndResetsNextSecond()
    {
        assertTrue(numbers.next(start).matches("HT[0-9]{14}0001"));
        assertEquals(200, IntStream.range(0, 200).parallel().mapToObj(i -> numbers.next(start)).distinct().count());
        assertTrue(numbers.next(start.plusSeconds(1)).endsWith("0001"));
    }

    @Test
    void invalidPeriodCannotReserveBed()
    {
        CheckInApplyDto form = application();
        form.getCheckInConfigDto().setFeeEndDate(start.minusSeconds(1));
        assertThrows(ServiceException.class, () -> service.apply(form, "admin"));
        verifyNoInteractions(mapper, facilities);
    }

    @Test
    void occupiedBedStopsApplication()
    {
        when(mapper.occupy(11L, "admin")).thenReturn(0);
        assertThrows(ServiceException.class, () -> service.apply(application(), "admin"));
        verifyNoInteractions(facilities);
        verify(mapper, never()).insertElder(any());
    }

    @Test
    void staleBedPriceCannotBeSigned()
    {
        CheckInApplyDto form = application();
        form.getCheckInConfigDto().setBedFee(BigDecimal.TEN);
        Bed bed = new Bed();
        bed.setRoomId(3L);
        Room room = new Room();
        room.setTypeStatus(1);
        room.setPrice(BigDecimal.ONE);
        when(mapper.occupy(11L, "admin")).thenReturn(1);
        when(facilities.bed(11L)).thenReturn(bed);
        when(facilities.lockRoom(3L)).thenReturn(room);
        when(mapper.lockEnabledLevel(9L)).thenReturn(new NursingLevel());
        ServiceException failure = assertThrows(ServiceException.class, () -> service.apply(form, "admin"));
        assertTrue(failure.getMessage().contains("床位费"));
        verify(mapper, never()).insertCheckIn(any());
    }

    @Test
    void databaseMessagesDoNotLeaveTheService()
    {
        when(mapper.occupy(11L, "admin")).thenThrow(new DataIntegrityViolationException("internal SQL"));
        ServiceException failure = assertThrows(ServiceException.class, () -> service.apply(application(), "admin"));
        assertTrue(failure.getMessage().startsWith("入住数据无法保存"));
    }

    @Test
    void missingStayDoesNotLoadPersonalInformation()
    {
        assertThrows(ServiceException.class, () -> service.detail(1L));
        verify(mapper, never()).elder(any());
    }

    private CheckInApplyDto application()
    {
        CheckInApplyDto form = new CheckInApplyDto();
        CheckInConfigDto config = new CheckInConfigDto();
        config.setStartDate(start);
        config.setEndDate(start.plusMonths(2));
        config.setFeeStartDate(start);
        config.setFeeEndDate(start.plusMonths(1));
        config.setBedId(11L);
        config.setNursingLevelId(9L);
        form.setCheckInConfigDto(config);
        return form;
    }
}

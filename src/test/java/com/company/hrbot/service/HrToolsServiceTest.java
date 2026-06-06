package com.company.hrbot.service;

import com.company.hrbot.model.Employee;
import com.company.hrbot.model.LeaveApplication;
import com.company.hrbot.model.LeaveBalance;
import com.company.hrbot.repository.EmployeeRepository;
import com.company.hrbot.repository.LeaveApplicationRepository;
import com.company.hrbot.repository.LeaveBalanceRepository;
import com.company.hrbot.repository.SalaryComponentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HrToolsServiceTest {

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private LeaveBalanceRepository leaveBalanceRepository;

    @Mock
    private LeaveApplicationRepository leaveApplicationRepository;

    @Mock
    private SalaryComponentRepository salaryComponentRepository;

    @InjectMocks
    private HrToolsService hrToolsService;

    private Employee testEmployee;

    @BeforeEach
    void setUp() {
        testEmployee = Employee.builder()
                .employeeId(1)
                .firstName("John")
                .lastName("Doe")
                .email("john.doe@company.com")
                .build();
    }

    @Test
    void applyLeave_YearBoundary_ShouldThrowException() {
        when(employeeRepository.findById(1)).thenReturn(Optional.of(testEmployee));

        Exception exception = assertThrows(RuntimeException.class, () -> hrToolsService.applyLeave(1, "CASUAL", "2026-12-30", "2027-01-02", "New Year trip"));

        assertTrue(exception.getMessage().contains("span across multiple calendar years"));
    }

    @Test
    void applyLeave_CasualInPast_ShouldThrowException() {
        when(employeeRepository.findById(1)).thenReturn(Optional.of(testEmployee));

        LocalDate pastDate = LocalDate.now().minusDays(5);

        Exception exception = assertThrows(RuntimeException.class, () -> hrToolsService.applyLeave(1, "CASUAL", pastDate.toString(), pastDate.toString(), "Past casual"));

        assertTrue(exception.getMessage().contains("Cannot apply for leave in the past"));
    }

    @Test
    void applyLeave_SickInPast_ShouldThrowException() {
        when(employeeRepository.findById(1)).thenReturn(Optional.of(testEmployee));
        
        LocalDate start = LocalDate.now().minusDays(5);
        LocalDate end = LocalDate.now().minusDays(3);
        
        Exception exception = assertThrows(RuntimeException.class, () -> hrToolsService.applyLeave(1, "SICK", start.toString(), end.toString(), "Past sick"));

        assertTrue(exception.getMessage().contains("Cannot apply for leave in the past"));
    }

    @Test
    void applyLeave_Weekends_ShouldExcludeAndThrowIfZero() {
        when(employeeRepository.findById(1)).thenReturn(Optional.of(testEmployee));

        // Thursday 2026-11-26 and Friday 2026-11-27 are workdays -> 2.0 days.
        // Saturday 2026-11-28 and Sunday 2026-11-29 are weekends -> excluded.
        // Total should be 2.0 days.
        
        LeaveBalance balance = LeaveBalance.builder()
                .employeeId(1)
                .leaveType("CASUAL")
                .balance(10.0)
                .used(0.0)
                .year(2026)
                .build();

        when(leaveBalanceRepository.findByEmployeeIdAndLeaveTypeAndYear(1, "CASUAL", 2026))
                .thenReturn(Optional.of(balance));

        when(leaveApplicationRepository.save(any(LeaveApplication.class)))
                .thenAnswer(invocation -> {
                    LeaveApplication app = invocation.getArgument(0);
                    app.setApplicationId(124);
                    return app;
                });

        when(leaveApplicationRepository.findByEmployeeIdOrderByAppliedAtDesc(1))
                .thenReturn(Collections.emptyList());

        Map<String, Object> result = hrToolsService.applyLeave(1, "CASUAL", "2026-11-26", "2026-11-29", "Weekend trip");
        assertEquals(2.0, (Double) result.get("numberOfDays"));
        
        // If we apply ONLY on weekend (2026-11-28 to 2026-11-29), it should throw exception because days == 0
        Exception exception = assertThrows(RuntimeException.class, () -> hrToolsService.applyLeave(1, "CASUAL", "2026-11-28", "2026-11-29", "Weekend only"));
        assertTrue(exception.getMessage().contains("consists entirely of weekends"));
    }

    @Test
    void applyLeave_Overlap_ShouldThrowException() {
        when(employeeRepository.findById(1)).thenReturn(Optional.of(testEmployee));

        // Mock an existing approved leave from 2026-06-10 to 2026-06-12
        LeaveApplication existing = LeaveApplication.builder()
                .applicationId(101)
                .employeeId(1)
                .leaveType("CASUAL")
                .startDate(LocalDate.of(2026, 6, 10))
                .endDate(LocalDate.of(2026, 6, 12))
                .status(LeaveApplication.Status.APPROVED)
                .build();

        when(leaveApplicationRepository.findByEmployeeIdOrderByAppliedAtDesc(1))
                .thenReturn(List.of(existing));

        // Try to apply for leave that overlaps (e.g. 2026-06-12 to 2026-06-14)
        Exception exception = assertThrows(RuntimeException.class, () -> hrToolsService.applyLeave(1, "CASUAL", "2026-06-12", "2026-06-14", "Overlap trip"));

        assertTrue(exception.getMessage().contains("overlap with an existing APPROVED"));
    }

    @Test
    void cancelLeave_Valid_ShouldRefundBalanceAndChangeStatus() {
        LeaveApplication application = LeaveApplication.builder()
                .applicationId(202)
                .employeeId(1)
                .leaveType("CASUAL")
                .startDate(LocalDate.of(2026, 8, 12))
                .endDate(LocalDate.of(2026, 8, 14))
                .numberOfDays(3.0)
                .status(LeaveApplication.Status.APPROVED)
                .build();

        LeaveBalance balance = LeaveBalance.builder()
                .employeeId(1)
                .leaveType("CASUAL")
                .balance(5.0)
                .used(3.0)
                .year(2026)
                .build();

        when(leaveApplicationRepository.findById(202)).thenReturn(Optional.of(application));
        when(leaveBalanceRepository.findByEmployeeIdAndLeaveTypeAndYear(1, "CASUAL", 2026))
                .thenReturn(Optional.of(balance));

        when(leaveApplicationRepository.save(any(LeaveApplication.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Map<String, Object> result = hrToolsService.cancelLeave(1, 202);

        assertEquals("CANCELLED", result.get("status"));
        assertEquals(3.0, (Double) result.get("restoredDays"));
        assertEquals(8.0, (Double) result.get("newBalance"));
    }
}

package com.company.hrbot.service;

import com.company.hrbot.model.Employee;
import com.company.hrbot.model.LeaveApplication;
import com.company.hrbot.model.LeaveBalance;
import com.company.hrbot.model.SalaryComponent;
import com.company.hrbot.repository.EmployeeRepository;
import com.company.hrbot.repository.LeaveApplicationRepository;
import com.company.hrbot.repository.LeaveBalanceRepository;
import com.company.hrbot.repository.SalaryComponentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class HrToolsService {

    private final EmployeeRepository employeeRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final LeaveApplicationRepository leaveApplicationRepository;
    private final SalaryComponentRepository salaryComponentRepository;

    @Tool(description = "Get basic employee information including name, email, department, and designation")
    public Employee getEmployeeInfo(Integer employeeId) {
        return employeeRepository.findById(employeeId)
                .orElseThrow(() -> new RuntimeException("Employee not found: " + employeeId));
    }

    @Tool(description = "Get the current leave balances for an employee for the current year")
    public List<LeaveBalance> getLeaveBalance(Integer employeeId) {
        int currentYear = LocalDate.now().getYear();
        return leaveBalanceRepository.findByEmployeeIdAndYear(employeeId, currentYear);
    }

    @Tool(description = "Get the salary breakdown (basic, HRA, bonus, etc.) for an employee")
    public List<SalaryComponent> getSalaryBreakdown(Integer employeeId) {
        return salaryComponentRepository.findByEmployeeId(employeeId);
    }

    @Tool(description = "Get the leave history/applications for an employee, including status, dates, and leave type. " +
            "Optionally filter by status such as PENDING, APPROVED, REJECTED, or CANCELLED.")
    public List<LeaveApplication> getLeaveApplications(
            Integer employeeId,
            @ToolParam(description = "Optional status filter. One of: PENDING, APPROVED, REJECTED, CANCELLED. Pass null or omit to fetch all.", required = false) String status) {

        if (status == null || status.isBlank()) {
            return leaveApplicationRepository.findByEmployeeIdOrderByAppliedAtDesc(employeeId);
        }
        try {
            LeaveApplication.Status s = LeaveApplication.Status.valueOf(status.trim().toUpperCase());
            return leaveApplicationRepository.findByEmployeeIdAndStatus(employeeId, s);
        } catch (IllegalArgumentException ex) {
            throw new RuntimeException("Invalid status. Allowed values: PENDING, APPROVED, REJECTED, CANCELLED");
        }
    }

    @Tool(description = "Apply for leave on behalf of an employee. " +
            "Validates the leave type, dates, and available balance, then creates a leave application " +
            "and deducts the requested days from the leave balance. " +
            "Returns a confirmation summary including the new balance.")
    @Transactional
    public Map<String, Object> applyLeave(
            Integer employeeId,
            @ToolParam(description = "Type of leave, e.g. CASUAL, SICK, EARNED, MATERNITY, PATERNITY. Must match an existing leave balance entry for the employee.") String leaveType,
            @ToolParam(description = "Leave start date in ISO format YYYY-MM-DD (inclusive).") String startDate,
            @ToolParam(description = "Leave end date in ISO format YYYY-MM-DD (inclusive).") String endDate,
            @ToolParam(description = "Optional reason for the leave.", required = false) String reason) {

        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new RuntimeException("Employee not found: " + employeeId));

        if (leaveType == null || leaveType.isBlank()) {
            throw new RuntimeException("leaveType is required");
        }
        String normalizedType = leaveType.trim().toUpperCase();

        LocalDate start;
        LocalDate end;
        try {
            start = LocalDate.parse(startDate);
            end = LocalDate.parse(endDate);
        } catch (Exception ex) {
            throw new RuntimeException("Invalid date format. Please use ISO format YYYY-MM-DD for startDate and endDate.");
        }

        if (end.isBefore(start)) {
            throw new RuntimeException("endDate (" + end + ") must be on or after startDate (" + start + ").");
        }

        if (start.getYear() != end.getYear()) {
            throw new RuntimeException("Leave applications cannot span across multiple calendar years (" + start.getYear() + " and " + end.getYear() + "). Please submit separate applications for each year.");
        }

        LocalDate today = LocalDate.now();
        if (start.isBefore(today)) {
            throw new RuntimeException("Cannot apply for leave in the past. startDate must be today or later.");
        }

        double days;
        if (normalizedType.equals("MATERNITY") || normalizedType.equals("PATERNITY")) {
            days = ChronoUnit.DAYS.between(start, end) + 1.0;
        } else {
            days = (double) start.datesUntil(end.plusDays(1))
                    .filter(date -> {
                        DayOfWeek dow = date.getDayOfWeek();
                        return dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY;
                    })
                    .count();
        }

        if (days <= 0) {
            throw new RuntimeException("The requested leave period (" + start + " to " + end + ") consists entirely of weekends. No leave balance will be deducted.");
        }

        List<LeaveApplication> activeLeaves = leaveApplicationRepository.findByEmployeeIdOrderByAppliedAtDesc(employeeId).stream()
                .filter(app -> app.getStatus() == LeaveApplication.Status.PENDING || app.getStatus() == LeaveApplication.Status.APPROVED)
                .toList();

        for (LeaveApplication active : activeLeaves) {
            if (!active.getStartDate().isAfter(end) && !active.getEndDate().isBefore(start)) {
                throw new RuntimeException("Requested leave dates overlap with an existing " + active.getStatus() + " " + active.getLeaveType() + " leave application (ID: " + active.getApplicationId() + ", from " + active.getStartDate() + " to " + active.getEndDate() + ").");
            }
        }

        int year = start.getYear();
        LeaveBalance balance = leaveBalanceRepository
                .findByEmployeeIdAndLeaveTypeAndYear(employeeId, normalizedType, year)
                .orElseThrow(() -> new RuntimeException(
                        "No " + normalizedType + " leave balance configured for employee " + employeeId + " in year " + year + "."));

        if (balance.getBalance() == null || balance.getBalance() < days) {
            throw new RuntimeException(
                    "Insufficient " + normalizedType + " leave balance. Requested " + days
                            + " day(s) but only " + (balance.getBalance() == null ? 0.0 : balance.getBalance())
                            + " day(s) remaining for year " + year + ".");
        }

        LeaveApplication application = LeaveApplication.builder()
                .employeeId(employeeId)
                .leaveType(normalizedType)
                .startDate(start)
                .endDate(end)
                .numberOfDays(days)
                .reason(reason)
                .status(LeaveApplication.Status.PENDING)
                .build();
        LeaveApplication saved = leaveApplicationRepository.save(application);

        balance.setUsed((balance.getUsed() == null ? 0.0 : balance.getUsed()) + days);
        balance.setBalance(balance.getBalance() - days);
        leaveBalanceRepository.save(balance);

        return Map.of(
                "applicationId", saved.getApplicationId(),
                "employeeId", employeeId,
                "employeeName", employee.getFirstName() + " " + employee.getLastName(),
                "leaveType", normalizedType,
                "startDate", start.toString(),
                "endDate", end.toString(),
                "numberOfDays", days,
                "status", saved.getStatus().name(),
                "remainingBalance", balance.getBalance(),
                "message", "Leave application submitted successfully and is pending approval."
        );
    }

    @Tool(description = "Cancel a pending or approved leave application. " +
            "Restores the deducted days back to the employee's leave balance " +
            "and updates the application status to CANCELLED.")
    @Transactional
    public Map<String, Object> cancelLeave(
            Integer employeeId,
            @ToolParam(description = "The ID of the leave application to cancel.") Integer applicationId) {

        LeaveApplication application = leaveApplicationRepository.findById(applicationId)
                .orElseThrow(() -> new RuntimeException("Leave application not found: " + applicationId));

        if (!application.getEmployeeId().equals(employeeId)) {
            throw new RuntimeException("Leave application " + applicationId + " does not belong to employee " + employeeId);
        }

        if (application.getStatus() == LeaveApplication.Status.CANCELLED) {
            throw new RuntimeException("Leave application " + applicationId + " is already CANCELLED.");
        }
        if (application.getStatus() == LeaveApplication.Status.REJECTED) {
            throw new RuntimeException("Leave application " + applicationId + " is already REJECTED and cannot be cancelled.");
        }

        // Restore balance
        int year = application.getStartDate().getYear();
        LeaveBalance balance = leaveBalanceRepository
                .findByEmployeeIdAndLeaveTypeAndYear(employeeId, application.getLeaveType(), year)
                .orElseThrow(() -> new RuntimeException(
                        "No " + application.getLeaveType() + " leave balance configured for employee " + employeeId + " in year " + year + "."));

        double daysToRestore = application.getNumberOfDays();
        balance.setUsed(Math.max(0.0, (balance.getUsed() == null ? 0.0 : balance.getUsed()) - daysToRestore));
        balance.setBalance(balance.getBalance() + daysToRestore);
        leaveBalanceRepository.save(balance);

        application.setStatus(LeaveApplication.Status.CANCELLED);
        LeaveApplication saved = leaveApplicationRepository.save(application);

        return Map.of(
                "applicationId", saved.getApplicationId(),
                "status", saved.getStatus().name(),
                "restoredDays", daysToRestore,
                "newBalance", balance.getBalance(),
                "message", "Leave application cancelled successfully and leave balance restored."
        );
    }
}

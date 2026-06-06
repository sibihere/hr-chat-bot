package com.company.hrbot.repository;

import com.company.hrbot.model.LeaveBalance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LeaveBalanceRepository extends JpaRepository<LeaveBalance, Integer> {

    List<LeaveBalance> findByEmployeeIdAndYear(Integer employeeId, Integer year);

    Optional<LeaveBalance> findByEmployeeIdAndLeaveTypeAndYear(Integer employeeId, String leaveType, Integer year);
}

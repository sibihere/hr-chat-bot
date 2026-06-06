package com.company.hrbot.repository;

import com.company.hrbot.model.LeaveApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface LeaveApplicationRepository extends JpaRepository<LeaveApplication, Integer> {

    List<LeaveApplication> findByEmployeeIdOrderByAppliedAtDesc(Integer employeeId);

    List<LeaveApplication> findByEmployeeIdAndStatus(Integer employeeId, LeaveApplication.Status status);

}

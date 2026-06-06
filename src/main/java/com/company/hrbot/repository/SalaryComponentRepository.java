package com.company.hrbot.repository;

import com.company.hrbot.model.SalaryComponent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SalaryComponentRepository extends JpaRepository<SalaryComponent, Integer> {

    List<SalaryComponent> findByEmployeeId(Integer employeeId);
}

package com.company.hrbot.repository;

import com.company.hrbot.model.HrDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DocumentRepository extends JpaRepository<HrDocument, Integer> {

}

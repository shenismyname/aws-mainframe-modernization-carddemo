package com.carddemo.repository;

import com.carddemo.domain.CardXref;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CardXrefRepository extends JpaRepository<CardXref, String> {

    List<CardXref> findByAcctId(Long acctId);

    List<CardXref> findByCustId(Long custId);
}

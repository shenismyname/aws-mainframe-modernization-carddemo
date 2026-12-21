package com.carddemo.repository;

import com.carddemo.domain.Transaction;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionRepository extends JpaRepository<Transaction, String> {

    List<Transaction> findByCardNum(String cardNum);

    List<Transaction> findByProcTsBetweenOrderByProcTsAsc(String startTs, String endTs);
}

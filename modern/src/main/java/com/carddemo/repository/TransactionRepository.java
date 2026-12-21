package com.carddemo.repository;

import com.carddemo.domain.Transaction;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionRepository extends JpaRepository<Transaction, String> {

    List<Transaction> findByCardNum(String cardNum);

    List<Transaction> findByProcTsBetweenOrderByProcTsAsc(String startTs, String endTs);

    List<Transaction> findAllByOrderByTranIdAsc(Pageable pageable);

    List<Transaction> findByTranIdGreaterThanEqualOrderByTranIdAsc(String startTranId, Pageable pageable);

    Optional<Transaction> findTopByOrderByTranIdDesc();
}

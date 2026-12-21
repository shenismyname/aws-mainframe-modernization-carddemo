package com.carddemo.repository;

import com.carddemo.domain.Card;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CardRepository extends JpaRepository<Card, String> {

    List<Card> findByAcctId(Long acctId);

    Slice<Card> findAllByOrderByCardNumAsc(Pageable pageable);

    Slice<Card> findByAcctIdOrderByCardNumAsc(Long acctId, Pageable pageable);
}

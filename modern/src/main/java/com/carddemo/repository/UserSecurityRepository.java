package com.carddemo.repository;

import com.carddemo.domain.UserSecurity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserSecurityRepository extends JpaRepository<UserSecurity, String> {

    List<UserSecurity> findAllByOrderByUserIdAsc(Pageable pageable);

    List<UserSecurity> findByUserIdGreaterThanEqualOrderByUserIdAsc(String startUserId, Pageable pageable);
}
